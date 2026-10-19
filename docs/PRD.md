# Eventify: Product Requirements Document (v1)

> Save this file as `docs/PRD.md` in the repo. The coding agent must re-read it at the start of every phase.

---

## 0. Instructions for the AI coding agent (read first)

**Working rules**
1. Build **one phase at a time** (see §11). After each phase, stop, summarize what was built, list how to run and test it, and wait for approval.
2. Follow this PRD exactly. Do **not** invent endpoints, tables, fields, roles or features that are not listed here. If something is unclear or missing, ask instead of guessing.
3. Do **not** add dependencies that are not listed in §3 without asking. Verify every dependency version against Maven Central / npm before using it. Never invent a version.
4. Keep **DTOs separate from entities**. Never return entities from controllers.
5. Use constructor injection, Bean Validation on all request DTOs, and a single global exception handler.
6. **Developer-owned core logic (§7):** do **not** implement the three core components in §7. Create only the interfaces/classes with the stated signatures and a clearly marked placeholder body (`// TODO(DEV): implement per PRD §7.x`). Log a `WARN` at startup for every placeholder still active.
7. Commit-ready code only: it must compile, start, and pass its tests at the end of each phase.
8. Never hardcode secrets. All secrets come from environment variables (§9).
9. Out-of-scope items (§2) must not be built, not even partially.

---

## 1. Product overview

**Eventify** is a college event management platform with two sides:

- **Admin side:** used by college club/society members to create events, book venues, run QR-based attendance, and issue certificates.
- **Student (participant) side:** used by students to discover events, register, mark attendance by scanning a QR, and download certificates.

**Problems it solves**
- Attendance is currently tracked on Google Sheets. It must be handled inside the platform with QR codes.
- Venues get double-booked and events clash. The system must prevent this.
- Certificates are issued manually and can be shared or forged. The system must issue certificates **only** to students whose attendance is marked, and each certificate must carry a **unique, verifiable QR**.

**v1 goal:** a working, demo-ready, extensible base covering the full event lifecycle: create → publish (with venue booking) → register → attend (QR) → complete → certificate → public verification.

---

## 2. Scope

### In scope (v1)
- Authentication (JWT) and three roles
- Clubs, venues, events (CRUD and lifecycle)
- Venue booking with clash prevention (core logic §7.1)
- Student registration with capacity limit and cancellation
- QR-based attendance with rotating QR (§7.2) and an admin manual fallback
- Attendance list and CSV export
- Certificate generation (PDF) for attended students only, with unique signed QR, download, and public verification (§7.3), plus revoke
- Angular web app for both sides
- Swagger/OpenAPI docs, seed data, README

### Out of scope (v1): do NOT build
- Faculty/admin approval workflow for events
- Email / SMS / push notifications
- Waitlist
- Event feedback / ratings
- Analytics dashboard
- Recommendations
- Payments / paid tickets
- Social login, password reset by email, refresh tokens
- Multi-college / multi-tenant support
- Mobile native apps

---

## 3. Tech stack and project setup

| Layer | Choice |
|---|---|
| Language | Java 21 (use 17 if 21 is unavailable) |
| Backend | Spring Boot 3.x (latest stable 3.x; Jakarta namespace), Maven |
| Security | Spring Security + JWT (`io.jsonwebtoken:jjwt-api`, `jjwt-impl`, `jjwt-jackson`) |
| Persistence | Spring Data JPA (Hibernate), MySQL 8, Flyway (`flyway-core`, `flyway-mysql`) |
| Validation | `spring-boot-starter-validation` |
| QR generation | `com.google.zxing:core` and `com.google.zxing:javase` |
| PDF generation | OpenPDF (`com.github.librepdf:openpdf`) |
| API docs | `org.springdoc:springdoc-openapi-starter-webmvc-ui` (use the version compatible with the chosen Boot version) |
| Boilerplate | Lombok (allowed for entities/DTOs; prefer Java records for response DTOs) |
| Testing | JUnit 5, Mockito, Spring Boot Test, Testcontainers MySQL (`org.testcontainers:mysql`) |
| Frontend | Angular (latest stable), standalone components, Angular Material, RxJS, Angular Router, HttpClient, Reactive Forms |
| QR scanning (browser) | A maintained Angular-compatible library (for example `@zxing/ngx-scanner`). Verify it supports the installed Angular version before using it |
| Dev infra | `docker-compose.yml` with MySQL 8 only (backend and frontend run locally) |

### Repository structure
```
eventify/
├── backend/
│   ├── pom.xml
│   └── src/main/java/com/eventify/
│       ├── EventifyApplication.java
│       ├── config/          (Security, CORS, OpenAPI, properties classes, scheduling)
│       ├── security/        (JwtService, JwtAuthFilter, UserDetails impl)
│       ├── controller/
│       ├── service/
│       ├── repository/
│       ├── entity/
│       ├── dto/             (request/ and response/ sub-packages)
│       ├── exception/       (custom exceptions, GlobalExceptionHandler, ErrorCode enum)
│       └── util/
│   └── src/main/resources/
│       ├── application.yml
│       ├── application-dev.yml
│       └── db/migration/    (Flyway: V1__init_schema.sql, V2__seed_dev_data.sql [dev only])
├── frontend/                (Angular app)
├── docs/
│   └── PRD.md
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

### Conventions
- Table and column names: `snake_case`. Java: `camelCase`. Primary keys: `BIGINT AUTO_INCREMENT`.
- Enums stored as `VARCHAR` (`@Enumerated(EnumType.STRING)`).
- `spring.jpa.hibernate.ddl-auto=validate`. **Flyway owns the schema.** Never use `update` or `create`.
- **Time:** store all timestamps in **UTC** (`Instant` in Java, `DATETIME(6)` in MySQL). Set `spring.jackson.time-zone=UTC` and `hibernate.jdbc.time_zone=UTC`. The API returns ISO-8601 UTC strings. The frontend displays in `Asia/Kolkata`.
- Base path for all APIs: `/api`.

---

## 4. Roles and permissions

| Role | Who | Notes |
|---|---|---|
| `SUPER_ADMIN` | College admin / faculty coordinator | Manages clubs, venues, users, club membership. Can view everything. |
| `CLUB_ADMIN` | Club/society member | Manages events **only for clubs they belong to** (via `club_members`). |
| `STUDENT` | Participant | Self-registers. Registers for events, marks attendance, downloads certificates. |

### Permission matrix

| Action | SUPER_ADMIN | CLUB_ADMIN | STUDENT | Public |
|---|:-:|:-:|:-:|:-:|
| Register / login | | | ✔ (register) | ✔ (login) |
| Manage clubs, club members | ✔ | | | |
| Manage venues | ✔ | | | |
| Change user roles | ✔ | | | |
| View clubs, venues, published events | ✔ | ✔ | ✔ | |
| Create/edit/publish/cancel/complete event | ✔ (any club) | ✔ (own clubs) | | |
| View registrations and attendance of an event | ✔ | ✔ (own clubs) | | |
| Register / cancel registration | | | ✔ | |
| Show attendance QR, manual attendance | ✔ | ✔ (own clubs) | | |
| Mark own attendance (scan) | | | ✔ | |
| Generate / revoke certificates | ✔ | ✔ (own clubs) | | |
| Download own certificate | | | ✔ | |
| Verify certificate | | | | ✔ |

"Own clubs" means the user has a row in `club_members` for the event's club. Enforce this in the **service layer**, not only with role annotations.

---

## 5. Data model

All tables include `created_at DATETIME(6) NOT NULL` where noted. Create everything in `V1__init_schema.sql`.

### 5.1 `users`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK, auto |
| name | VARCHAR(100) | NOT NULL |
| email | VARCHAR(150) | NOT NULL, UNIQUE |
| password_hash | VARCHAR(100) | NOT NULL (BCrypt) |
| role | VARCHAR(20) | NOT NULL (`SUPER_ADMIN`, `CLUB_ADMIN`, `STUDENT`) |
| roll_number | VARCHAR(30) | NULL, UNIQUE (required for students at registration) |
| department | VARCHAR(80) | NULL |
| year_of_study | TINYINT | NULL (1 to 5) |
| active | BOOLEAN | NOT NULL DEFAULT TRUE |
| created_at | DATETIME(6) | NOT NULL |

### 5.2 `clubs`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| name | VARCHAR(100) | NOT NULL, UNIQUE |
| description | VARCHAR(500) | NULL |
| active | BOOLEAN | NOT NULL DEFAULT TRUE |
| created_at | DATETIME(6) | NOT NULL |

### 5.3 `club_members`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| club_id | BIGINT | FK → clubs, NOT NULL |
| user_id | BIGINT | FK → users, NOT NULL |
| member_role | VARCHAR(20) | NOT NULL (`ADMIN`, `MEMBER`) |
| created_at | DATETIME(6) | NOT NULL |

UNIQUE (`club_id`, `user_id`). Only users with `member_role = ADMIN` and global role `CLUB_ADMIN` can manage that club's events.

### 5.4 `venues`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| name | VARCHAR(100) | NOT NULL, UNIQUE |
| building | VARCHAR(100) | NULL |
| capacity | INT | NOT NULL, > 0 |
| description | VARCHAR(500) | NULL |
| active | BOOLEAN | NOT NULL DEFAULT TRUE |
| created_at | DATETIME(6) | NOT NULL |

### 5.5 `events`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| club_id | BIGINT | FK → clubs, NOT NULL |
| title | VARCHAR(150) | NOT NULL |
| description | TEXT | NULL |
| category | VARCHAR(20) | NOT NULL (`TECHNICAL`, `CULTURAL`, `SPORTS`, `WORKSHOP`, `SEMINAR`, `OTHER`) |
| venue_id | BIGINT | FK → venues, NOT NULL |
| start_time | DATETIME(6) | NOT NULL (UTC) |
| end_time | DATETIME(6) | NOT NULL (UTC) |
| registration_deadline | DATETIME(6) | NOT NULL (UTC) |
| capacity | INT | NOT NULL, > 0 |
| status | VARCHAR(20) | NOT NULL (`DRAFT`, `PUBLISHED`, `CANCELLED`, `COMPLETED`) |
| created_by | BIGINT | FK → users, NOT NULL |
| created_at | DATETIME(6) | NOT NULL |
| updated_at | DATETIME(6) | NOT NULL |

Indexes: (`club_id`), (`venue_id`, `start_time`, `end_time`), (`status`, `start_time`).

### 5.6 `venue_bookings`
One row per **published** event. This table is the source of truth for venue occupancy.
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| venue_id | BIGINT | FK → venues, NOT NULL |
| event_id | BIGINT | FK → events, NOT NULL, UNIQUE |
| start_time | DATETIME(6) | NOT NULL |
| end_time | DATETIME(6) | NOT NULL |
| status | VARCHAR(20) | NOT NULL (`ACTIVE`, `CANCELLED`) |
| created_at | DATETIME(6) | NOT NULL |

Index: (`venue_id`, `status`, `start_time`, `end_time`). CHECK `end_time > start_time`.

### 5.7 `registrations`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| event_id | BIGINT | FK, NOT NULL |
| user_id | BIGINT | FK, NOT NULL |
| status | VARCHAR(20) | NOT NULL (`REGISTERED`, `CANCELLED`) |
| registered_at | DATETIME(6) | NOT NULL |
| cancelled_at | DATETIME(6) | NULL |

UNIQUE (`event_id`, `user_id`). Re-registering after cancelling reactivates the same row.

### 5.8 `attendance`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| event_id | BIGINT | FK, NOT NULL |
| user_id | BIGINT | FK, NOT NULL |
| marked_at | DATETIME(6) | NOT NULL |
| method | VARCHAR(10) | NOT NULL (`QR`, `MANUAL`) |
| marked_by | BIGINT | FK → users, NULL (set for `MANUAL`) |

UNIQUE (`event_id`, `user_id`).

### 5.9 `certificates`
| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK |
| event_id | BIGINT | FK, NOT NULL |
| user_id | BIGINT | FK, NOT NULL |
| certificate_code | VARCHAR(64) | NOT NULL, UNIQUE (random UUID string) |
| status | VARCHAR(10) | NOT NULL (`ISSUED`, `REVOKED`) |
| issued_at | DATETIME(6) | NOT NULL |
| revoked_at | DATETIME(6) | NULL |
| revoked_reason | VARCHAR(255) | NULL |

UNIQUE (`event_id`, `user_id`). The PDF is **generated on demand** from this row (no file storage in v1). The signature is **computed**, not stored.

### 5.10 Relationships summary
- club 1—N events; venue 1—N events; event 1—1 venue_booking (once published)
- event 1—N registrations; event 1—N attendance; event 1—N certificates
- user N—M clubs via `club_members`

---

## 6. Business rules

### 6.1 Event lifecycle
```
DRAFT → PUBLISHED → COMPLETED
   \        \
    \        → CANCELLED
     → (delete allowed only in DRAFT)
```
- **Create:** always starts as `DRAFT`. No venue booking exists yet.
- **Publish:** runs both conflict checks (§7.1), creates the `venue_bookings` row (`ACTIVE`), and sets `PUBLISHED`. All of this happens in **one transaction**.
- **Edit:** allowed in `DRAFT` and `PUBLISHED`. For `PUBLISHED`, if venue or time changes, re-run conflict checks (excluding this event) and update the booking, atomically. `CANCELLED` and `COMPLETED` events cannot be edited. A published event's `clubId` cannot change.
- **Cancel:** only from `PUBLISHED`. Sets the booking to `CANCELLED`, frees the venue slot, and keeps registrations for reference. Students can no longer register or mark attendance.
- **Complete:** a manual endpoint (allowed once `now >= start_time`) **and** an automatic scheduled job (every 5 minutes) that sets `PUBLISHED` events with `end_time < now` to `COMPLETED`.
- **Delete:** only `DRAFT` events.

### 6.2 Event validation
- `end_time > start_time`; minimum duration 15 minutes.
- `start_time` must be in the future at creation and publish time.
- `registration_deadline <= start_time`.
- `capacity <= venue.capacity` and `capacity > 0`.
- Venue must be `active`. Club must be `active`.

### 6.3 Clash rules (enforced at publish and on edit of a published event)
1. **Venue clash:** the same venue cannot have two `ACTIVE` bookings whose time ranges overlap.
2. **Club clash:** the same club cannot have two `PUBLISHED` events whose time ranges overlap.
3. **Student clash:** a student cannot hold two `REGISTERED` registrations for events whose time ranges overlap (checked at registration).

Overlap uses half-open intervals: `A.start < B.end AND A.end > B.start`. Back-to-back events (one ends exactly when the next starts) are **allowed**. A configurable buffer (`eventify.booking.buffer-minutes`, default `0`) can be added to venue checks.

### 6.4 Registration rules
- Only students can register. Event must be `PUBLISHED`, `now < registration_deadline`, and `now < start_time`.
- `REGISTERED` count must be below `capacity`. The capacity check and insert must be race-safe (lock the event row for the transaction, or use an equivalent atomic approach).
- A student cannot register twice. They get `ALREADY_REGISTERED`.
- A student cannot register if they have an overlapping registration (rule 6.3.3).
- Cancelling is allowed until `start_time`. It sets status `CANCELLED` and frees capacity.

### 6.5 Attendance rules
- Attendance can be marked only for `PUBLISHED` events, only by a student with a `REGISTERED` registration for that event.
- **Attendance window:** from `start_time − 15 min` to `end_time + 30 min` (configurable: `eventify.attendance.open-before-minutes`, `eventify.attendance.close-after-minutes`). Outside the window return `ATTENDANCE_WINDOW_CLOSED`.
- One attendance row per student per event. Marking again is idempotent: return success with the existing record.
- Methods: `QR` (student scans the admin's rotating QR) and `MANUAL` (admin marks a registered student, same window rule not required, event must be `PUBLISHED` or `COMPLETED`).
- **QR flow:** the admin opens the event's attendance screen, which shows a QR that rotates every N seconds (§7.2). The logged-in student scans it with the web app's camera scanner. The app sends the token to the backend. The backend validates the token and identifies the student **from the JWT**. A screenshot of the QR therefore expires quickly and cannot mark attendance for anyone who is not logged in and registered.

### 6.6 Certificate rules
- Generation is allowed only when the event is `COMPLETED`.
- A certificate is created **only** for users who have an `attendance` row for that event. Registered-but-absent students must never get one.
- Generation is **idempotent**: running it again creates certificates only for attendees who don't have one.
- Each certificate has a unique `certificate_code` (random UUID) and a signed verification link/QR (§7.3). Two certificates never share a QR.
- Students can download only their own certificate (PDF, generated on demand). Admins of the club (or SUPER_ADMIN) can download any for their events.
- **Revoke:** sets `REVOKED`, with a reason. Verification then shows the revoked status. Revoked certificates cannot be downloaded by the student.
- **PDF content:** certificate title, student name, roll number, event title, club name, event date, venue, issue date, certificate code (text), QR image (links to the public verify URL), and a footer "Verify at <FRONTEND_BASE_URL>/verify". Simple, clean A4 landscape layout.

### 6.7 User rules
- Public self-registration creates only `STUDENT` users (roll number, department, year required).
- `CLUB_ADMIN` accounts are created by promoting a user (SUPER_ADMIN changes the role) and adding them to a club as `ADMIN`.
- Passwords: minimum 8 characters, at least one letter and one digit. Stored with BCrypt.

---

## 7. Developer-owned core logic (DO NOT IMPLEMENT)

These three components are the intellectual core of the project and will be **written by the developer**. The agent must create only the scaffolding below: the interface, the class, and call sites wired into the rest of the app. Placeholder bodies must be clearly marked `// TODO(DEV): implement per PRD §7.x` and log a startup `WARN`. The placeholders exist only so that the rest of the app compiles and runs.

### 7.1 Conflict detection: `ConflictService`
```java
public interface ConflictService {
    /** Throws VenueConflictException (code VENUE_CONFLICT) if the venue has an ACTIVE
     *  booking overlapping [start, end). Ignores bookings of excludeEventId (may be null). */
    void assertVenueAvailable(Long venueId, Instant start, Instant end, Long excludeEventId);

    /** Throws ClubConflictException (code CLUB_EVENT_CONFLICT) if the club has a PUBLISHED
     *  event overlapping [start, end). Ignores excludeEventId (may be null). */
    void assertClubFree(Long clubId, Instant start, Instant end, Long excludeEventId);
}
```
- **Placeholder behavior:** no-op.
- **Called from:** `EventService.publish()` and `EventService.update()` (published events), always inside the same `@Transactional` method that writes the booking.
- **Requirements the developer must meet** (for the agent to leave room for): half-open overlap logic, cancelled bookings ignored, concurrency safety (two simultaneous publishes for the same venue and slot must not both succeed; suggested approach is a pessimistic write lock on the venue row inside the transaction), and the conflict error should carry the conflicting event's title and time in its message.
- The agent must also expose a `VenueBookingRepository` query method placeholder for overlap lookups (signature only).

### 7.2 Attendance QR token: `AttendanceTokenService`
```java
public interface AttendanceTokenService {
    /** Returns a signed, short-lived token for the event at the given instant. */
    String generate(Long eventId, Instant now);

    /** Validates signature and freshness. Returns the eventId encoded in the token.
     *  Throws QrInvalidException (QR_INVALID) or QrExpiredException (QR_EXPIRED). */
    Long validate(String token, Instant now);
}
```
- **Placeholder behavior:** `generate` returns `"DEV-" + eventId`; `validate` parses that and returns the id (no expiry).
- **Config:** `eventify.attendance.qr-rotation-seconds` (default 30), secret from env `QR_HMAC_SECRET`.
- **Requirements the developer must meet:** stateless HMAC-SHA256 token, time-window based (`floor(epochSeconds / rotationSeconds)`), accepts the current and the previous window, constant-time signature comparison, and no student data inside the token.
- **Called from:** `AttendanceService.getCurrentQr(eventId)` (admin) and `AttendanceService.mark(token, studentId)` (student).
- The agent **does** implement everything around it: QR image rendering with ZXing, registration check, window check, idempotent insert.

### 7.3 Certificate code and verification: `CertificateSignatureService`
```java
public interface CertificateSignatureService {
    /** New unique, unguessable certificate code (random UUID string). */
    String newCode();

    /** Signature for a certificate code (URL-safe string). */
    String sign(String certificateCode);

    /** True only if the signature matches the code. */
    boolean verify(String certificateCode, String signature);
}
```
- **Placeholder behavior:** `newCode` returns a random UUID; `sign` returns `"DEV"`; `verify` returns `true`.
- **Secret:** env `CERT_HMAC_SECRET`.
- **Requirements the developer must meet:** HMAC-SHA256 over the code, Base64URL encoded (no padding), constant-time comparison.
- **QR content (agent implements):** `{FRONTEND_BASE_URL}/verify/{certificateCode}?sig={signature}`.
- **Called from:** `CertificateService.generateForEvent()` (builds the QR), `CertificatePublicController.verify()` (checks the signature, then looks up the code).
- The agent **does** implement everything around it: eligibility check, PDF rendering, DB lookup, revoked-status handling, and the public response shape.

---

## 8. REST API

### 8.1 Conventions
- JSON everywhere. Auth header: `Authorization: Bearer <jwt>`.
- Pagination query params: `page` (0-based, default 0), `size` (default 10, max 100), `sort` (for example `startTime,asc`). Paged response shape:
```json
{ "content": [], "page": 0, "size": 10, "totalElements": 0, "totalPages": 0 }
```
- Error response shape (all errors):
```json
{
  "timestamp": "2026-10-19T10:15:30Z",
  "status": 409,
  "error": "Conflict",
  "code": "VENUE_CONFLICT",
  "message": "Venue is already booked for 'AI Workshop' from ...",
  "path": "/api/events/12/publish",
  "fieldErrors": [ { "field": "capacity", "message": "must be greater than 0" } ]
}
```
- `fieldErrors` appears only for validation errors (400).

### 8.2 Error codes
| Code | HTTP | When |
|---|---|---|
| VALIDATION_FAILED | 400 | Bean Validation failed |
| BAD_REQUEST_RULE | 400 | Business rule violated (for example end before start) |
| UNAUTHORIZED | 401 | Missing or invalid JWT |
| INVALID_CREDENTIALS | 401 | Wrong email or password |
| FORBIDDEN | 403 | Role or club ownership check failed |
| NOT_FOUND | 404 | Entity does not exist |
| EMAIL_TAKEN / ROLL_NUMBER_TAKEN | 409 | Duplicate user |
| VENUE_CONFLICT | 409 | §7.1 |
| CLUB_EVENT_CONFLICT | 409 | §7.1 |
| STUDENT_SCHEDULE_CONFLICT | 409 | Overlapping registration |
| EVENT_FULL | 409 | Capacity reached |
| ALREADY_REGISTERED | 409 | Duplicate registration |
| REGISTRATION_CLOSED | 400 | Deadline passed or event not published |
| INVALID_EVENT_STATE | 409 | Action not allowed in current status |
| NOT_REGISTERED | 403 | Student not registered for the event |
| ATTENDANCE_WINDOW_CLOSED | 400 | Outside attendance window |
| QR_INVALID / QR_EXPIRED | 400 | §7.2 |
| CERTIFICATE_NOT_ELIGIBLE | 403 | No attendance row, or event not completed |

### 8.3 Endpoints

**Auth** (`/api/auth`)
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/register` | public | Student self-registration → `AuthResponse` |
| POST | `/login` | public | → `AuthResponse` |
| GET | `/me` | any | Current user → `UserDto` |

**Users** (`/api/users`)
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/` | SUPER_ADMIN | Paged list; filters `role`, `q` (name/email/roll) |
| PATCH | `/{id}/role` | SUPER_ADMIN | Body `{ "role": "CLUB_ADMIN" }` |
| PATCH | `/{id}/active` | SUPER_ADMIN | Body `{ "active": false }` |

**Clubs** (`/api/clubs`)
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/` | any | All active clubs (not paged) |
| GET | `/{id}` | any | One club |
| POST | `/` | SUPER_ADMIN | Create (`ClubRequest`) |
| PUT | `/{id}` | SUPER_ADMIN | Update |
| PATCH | `/{id}/active` | SUPER_ADMIN | Activate/deactivate |
| GET | `/{id}/members` | SUPER_ADMIN, club ADMIN | List members |
| POST | `/{id}/members` | SUPER_ADMIN | Body `{ "userId": 5, "memberRole": "ADMIN" }` |
| DELETE | `/{id}/members/{userId}` | SUPER_ADMIN | Remove member |

**Venues** (`/api/venues`)
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/` | any | All active venues (not paged) |
| GET | `/{id}` | any | One venue |
| POST | `/` | SUPER_ADMIN | Create (`VenueRequest`) |
| PUT | `/{id}` | SUPER_ADMIN | Update |
| PATCH | `/{id}/active` | SUPER_ADMIN | Activate/deactivate |
| GET | `/{id}/availability?date=YYYY-MM-DD` | any | Active bookings that day → `[ { eventId, title, startTime, endTime } ]`. The date is interpreted in `Asia/Kolkata`. |

**Events** (`/api/events`)
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/` | any | Paged **PUBLISHED/COMPLETED** events. Filters: `q`, `clubId`, `category`, `venueId`, `from`, `to`, `upcoming` (bool) |
| GET | `/manage` | CLUB_ADMIN, SUPER_ADMIN | Paged events of the user's clubs (all statuses). Filters: `status`, `clubId` |
| GET | `/{id}` | any | One event (students see only PUBLISHED/COMPLETED; admins of the club see all) |
| POST | `/` | CLUB_ADMIN (own club), SUPER_ADMIN | Create as DRAFT (`EventRequest`) |
| PUT | `/{id}` | same | Update (§6.1) |
| DELETE | `/{id}` | same | Delete DRAFT only |
| POST | `/{id}/publish` | same | Conflict checks + booking (§6.1, §7.1) |
| POST | `/{id}/cancel` | same | Cancel (body optional `{ "reason": "..." }`) |
| POST | `/{id}/complete` | same | Manual complete |

**Registrations**
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/events/{id}/register` | STUDENT | Register (§6.4) → `RegistrationDto` |
| DELETE | `/api/events/{id}/register` | STUDENT | Cancel own registration |
| GET | `/api/me/registrations` | STUDENT | Paged own registrations with event summary; filter `status` |
| GET | `/api/events/{id}/registrations` | club ADMIN, SUPER_ADMIN | Paged registrants |

**Attendance**
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/events/{id}/attendance/qr` | club ADMIN, SUPER_ADMIN | Current rotating QR → `AttendanceQrResponse` |
| POST | `/api/attendance/mark` | STUDENT | Body `{ "token": "..." }` → `AttendanceDto` |
| POST | `/api/events/{id}/attendance/manual` | club ADMIN, SUPER_ADMIN | Body `{ "userId": 12 }` |
| GET | `/api/events/{id}/attendance` | club ADMIN, SUPER_ADMIN | Paged attendance list; summary header with `registeredCount`, `attendedCount` |
| GET | `/api/events/{id}/attendance/export` | club ADMIN, SUPER_ADMIN | CSV download: name, roll number, department, year, email, marked_at, method |
| GET | `/api/me/attendance` | STUDENT | Own attendance history |

**Certificates**
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/events/{id}/certificates/generate` | club ADMIN, SUPER_ADMIN | Idempotent bulk generate for attendees → `{ "created": n, "alreadyExisted": m }` |
| GET | `/api/events/{id}/certificates` | club ADMIN, SUPER_ADMIN | Paged certificate list |
| GET | `/api/me/certificates` | STUDENT | Own certificates |
| GET | `/api/certificates/{id}/download` | owner or club ADMIN/SUPER_ADMIN | PDF (`application/pdf`) |
| POST | `/api/certificates/{id}/revoke` | club ADMIN, SUPER_ADMIN | Body `{ "reason": "..." }` |
| GET | `/api/public/certificates/verify/{code}?sig=...` | **public** | → `VerifyCertificateResponse` |

### 8.4 DTO catalog
- `RegisterRequest`: name, email, password, rollNumber, department, yearOfStudy
- `LoginRequest`: email, password
- `AuthResponse`: accessToken, tokenType (`"Bearer"`), expiresInSeconds, user (`UserDto`)
- `UserDto`: id, name, email, role, rollNumber, department, yearOfStudy, active, clubs `[ { clubId, clubName, memberRole } ]`
- `ClubRequest` / `ClubDto`: name, description (+ id, active in response)
- `VenueRequest` / `VenueDto`: name, building, capacity, description (+ id, active in response)
- `EventRequest`: clubId, title, description, category, venueId, startTime, endTime, registrationDeadline, capacity
- `EventDto`: id, club (id, name), title, description, category, venue (`VenueDto`), startTime, endTime, registrationDeadline, capacity, registeredCount, status, createdAt, updatedAt, `myRegistrationStatus` (for students: `REGISTERED` / `CANCELLED` / null), `registrationOpen` (boolean)
- `RegistrationDto`: id, event (id, title, startTime, endTime, status), user (id, name, rollNumber, department, yearOfStudy), status, registeredAt
- `AttendanceQrResponse`: eventId, token, qrImageBase64 (PNG), expiresAt, refreshInSeconds
- `MarkAttendanceRequest`: token
- `AttendanceDto`: id, eventId, user (id, name, rollNumber, department, yearOfStudy), markedAt, method
- `CertificateDto`: id, eventId, eventTitle, clubName, certificateCode, status, issuedAt, user (id, name, rollNumber) (user included for admin views)
- `VerifyCertificateResponse`: valid (boolean), status (`ISSUED` / `REVOKED` / null), holderName, eventTitle, clubName, eventDate, issuedAt. Never include email or full roll number. If the signature is invalid or the code is unknown: `valid=false` with null fields and **HTTP 200** (do not reveal which part failed).

---

## 9. Security and configuration

### 9.1 Security
- Stateless sessions, JWT access token only (default expiry 24 h, `eventify.jwt.expiry-minutes`). Claims: `sub` (user id), `email`, `role`.
- `JwtAuthFilter` validates the token per request. Passwords hashed with BCrypt.
- Method security (`@PreAuthorize`) for roles **plus** service-layer club-ownership checks (§4).
- CORS: allow the frontend origin (`http://localhost:4200` in dev, configurable via `FRONTEND_BASE_URL`).
- CSRF disabled (stateless API). `/api/auth/**`, `/api/public/**`, Swagger UI and `/v3/api-docs/**` are public. Everything else requires authentication.
- Never log passwords, tokens, or secrets. Never return `password_hash`.
- A deactivated user (`active=false`) cannot log in and existing tokens are rejected.

### 9.2 Environment variables (`.env.example`)
```
DB_URL=jdbc:mysql://localhost:3306/eventify?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
DB_USER=eventify
DB_PASSWORD=change-me
JWT_SECRET=change-me-min-32-chars-random
QR_HMAC_SECRET=change-me-min-32-chars-random
CERT_HMAC_SECRET=change-me-min-32-chars-random
FRONTEND_BASE_URL=http://localhost:4200
```

### 9.3 `application.yml` custom properties
```
eventify.jwt.expiry-minutes: 1440
eventify.booking.buffer-minutes: 0
eventify.attendance.qr-rotation-seconds: 30
eventify.attendance.open-before-minutes: 15
eventify.attendance.close-after-minutes: 30
eventify.scheduler.auto-complete-cron: "0 */5 * * * *"
```
Bind these with a `@ConfigurationProperties` class.

### 9.4 Seed data (dev profile only, via `V2__seed_dev_data.sql` or a dev-only `CommandLineRunner`)
- 1 SUPER_ADMIN: `admin@eventify.local` (dev password set in `application-dev.yml`)
- 2 clubs, 3 venues (different capacities), 1 CLUB_ADMIN (member of club 1), 2 STUDENT users
- Seed data must never run in a non-dev profile.

---

## 10. Frontend (Angular)

### 10.1 General
- Standalone components, lazy-loaded feature routes, Angular Material UI, Reactive Forms with validation messages.
- `environment.ts` with `apiBaseUrl`.
- `AuthService` stores the JWT in `localStorage` (acceptable for v1) and exposes the current user (use signals or a `BehaviorSubject`).
- **HTTP interceptor:** attach the JWT, and on `401` clear the session and redirect to `/login`.
- **Guards:** `authGuard` (logged in), `roleGuard(roles[])`.
- A global error handler/snackbar that reads the backend `code` and `message`.
- Show all times in `Asia/Kolkata`. Convert on input (form → UTC ISO string) and on display.
- Responsive layout (usable on mobile, because students scan QR codes from phones).

### 10.2 Routes and pages

**Public**
- `/login`, `/register`
- `/verify/:code` : public certificate verification page. Reads `sig` from the query string, calls the public verify API, and shows a clear VALID / REVOKED / INVALID result with holder name, event, club, date.

**Student** (role `STUDENT`)
- `/events` : paged event list with search and filters (club, category, date range, upcoming). Cards show title, club, venue, date/time, seats left.
- `/events/:id` : event detail. Register / Cancel button with proper disabled states and reason (full, deadline passed, already registered). Shows the schedule-conflict error clearly.
- `/my/registrations` : tabs for upcoming and past; cancel action.
- `/attendance/scan` : camera QR scanner. Reads the token and calls `POST /api/attendance/mark`. Shows success or an error by code. Include a **dev fallback input** to paste a token manually, shown only when `environment.production` is false.
- `/my/certificates` : list with download button and status badge.

**Admin** (roles `CLUB_ADMIN`, `SUPER_ADMIN`), under `/admin`
- `/admin` : dashboard with simple counts (my events by status, upcoming events) using existing list endpoints only (no analytics APIs).
- `/admin/events` : table of managed events with status filter and actions (edit, publish, cancel, complete, delete for draft).
- `/admin/events/new` and `/admin/events/:id/edit` : event form. Venue dropdown, date-time pickers, and an **availability panel** that calls `/venues/{id}/availability` for the chosen date so the user can see booked slots before publishing. Show clash errors (`VENUE_CONFLICT`, `CLUB_EVENT_CONFLICT`) clearly.
- `/admin/events/:id/registrations` : registrants table (paged) with registered/attended status.
- `/admin/events/:id/attendance` : shows the **rotating QR**. It auto-refreshes every `refreshInSeconds` with a visible countdown, and shows a live attended-count (poll every 10 s) and the attendance table. Has a manual-mark action (pick from registrants) and an Export CSV button.
- `/admin/events/:id/certificates` : Generate button (enabled only when the event is COMPLETED), table with status, download and revoke (with reason dialog).

**Super admin only** (role `SUPER_ADMIN`), under `/admin`
- `/admin/clubs` : CRUD and members management
- `/admin/venues` : CRUD and activate/deactivate
- `/admin/users` : list, search, change role, activate/deactivate

### 10.3 UX requirements
- Loading states and empty states on every list.
- Confirmation dialogs for destructive actions (cancel event, revoke certificate, delete).
- Navigation shows the role-appropriate menu only.
- QR scanning needs a secure context (HTTPS or `localhost`). Mention this in the README.

---

## 11. Build phases and acceptance criteria

> The agent must stop after each phase and wait for approval.

**Phase 0: Repo and tooling**
- Create the structure from §3, `.gitignore`, `.env.example`, `docker-compose.yml` (MySQL 8 with a volume), a README skeleton.
- *Done when:* `docker compose up` starts MySQL and the repo tree matches §3.

**Phase 1: Backend skeleton and schema**
- Spring Boot project with the §3 dependencies, config classes, `@ConfigurationProperties`, `V1__init_schema.sql` for **all** tables in §5, JPA entities and repositories, `ErrorCode`, the global exception handler, and the OpenAPI config.
- *Done when:* the app starts against MySQL, Flyway migrates cleanly, Hibernate `validate` passes, and Swagger UI loads.

**Phase 2: Authentication and security**
- Register, login, `/me`, JWT filter, BCrypt, role security, user admin endpoints (§8.3), dev seed data.
- *Done when:* a student can register and log in, protected endpoints return 401/403 correctly, and SUPER_ADMIN can change a role. Tests for auth flows pass.

**Phase 3: Clubs, venues, events + conflict scaffolding**
- Clubs (with members), venues (with availability), events CRUD and lifecycle (publish/cancel/complete/delete), the auto-complete scheduler, club-ownership checks, and the §7.1 scaffolding with a no-op placeholder.
- *Done when:* all §8.3 endpoints for these groups work and event validation rules (§6.2) are enforced. Publish creates the booking row. A club admin cannot touch another club's events.

**Developer step D1:** implement §7.1 (`ConflictService`) and add concurrency tests.

**Phase 4: Registrations**
- Register/cancel, capacity check (race-safe), student schedule clash, my registrations, admin registrant list.
- *Done when:* capacity, duplicate, deadline, and student-clash rules (§6.4) are covered by tests.

**Phase 5: Attendance**
- QR image rendering with the §7.2 scaffolding, mark endpoint, window check, manual attendance, list, CSV export, my attendance.
- *Done when:* with the placeholder token an end-to-end flow works: registered student marks attendance, an unregistered student gets `NOT_REGISTERED`, and the window rule is enforced.

**Developer step D2:** implement §7.2 (`AttendanceTokenService`).

**Phase 6: Certificates**
- Bulk generate (attendees only, idempotent), PDF rendering with QR, download with ownership checks, revoke, public verify endpoint, §7.3 scaffolding.
- *Done when:* an absent student gets no certificate, regenerating creates no duplicates, the PDF opens correctly with its QR, and the verify endpoint returns the right result for issued, revoked, and unknown codes.

**Developer step D3:** implement §7.3 (`CertificateSignatureService`).

**Phase 7: Angular foundation**
- App shell, Material theme, routing, `AuthService`, interceptor, guards, login/register, role-based navigation, error handling, the public `/verify/:code` page.
- *Done when:* login works for all three roles and routes are protected correctly.

**Phase 8: Angular student side**
- `/events`, `/events/:id`, `/my/registrations`, `/attendance/scan`, `/my/certificates`.
- *Done when:* a student can complete the full journey against the real backend.

**Phase 9: Angular admin side**
- All `/admin/**` pages in §10.2.
- *Done when:* a club admin can run a full event end-to-end: create → check availability → publish → show QR → mark attendance → complete → generate certificates.

**Phase 10: Hardening and docs**
- Fix issues found in end-to-end testing, tighten validation messages, complete the README (setup, env vars, run steps, seed accounts, API docs link, the HTTPS-for-camera note), add a Postman collection or rely on the OpenAPI export, and add a short architecture overview with the ER diagram in `docs/`.
- *Done when:* a fresh clone can be run by following the README alone.

---

## 12. Testing and quality

- **Unit tests:** services (registration rules, event validation, certificate eligibility).
- **Integration tests:** Testcontainers MySQL (or a local MySQL profile) for repositories and the auth, event, registration, attendance and certificate flows.
- **Required scenarios:**
  - Student cannot register for a full event, after the deadline, twice, or for overlapping events.
  - Club admin cannot manage another club's event.
  - Attendance rejected outside the window and for unregistered students.
  - Certificates are never created for absent students; bulk generation is idempotent.
  - Verify endpoint: issued, revoked, unknown code, bad signature.
  - (Developer-written) concurrent publish test for §7.1, and token expiry tests for §7.2.
- Code style: consistent formatting, no unused code, meaningful names, no `System.out.println` (use SLF4J).
- Every endpoint is visible and documented in Swagger UI with request/response examples.

---

## 13. Appendix: prompts to give the agent

**Standard prefix (use every time)**
> Read `docs/PRD.md` fully. You are building Eventify. Follow §0 strictly: one phase at a time, no extra features, no unlisted dependencies, and do not implement the developer-owned logic in §7 (scaffold with marked placeholders only). Build **Phase N** from §11, run the app/tests, then stop and give me: what you built, how to run it, how to test it, and any assumptions or deviations.

**Per phase**
- Phase 0: "Build Phase 0."
- Phase 1: "Build Phase 1. Include every table in §5 in a single Flyway V1 migration."
- Phase 2: "Build Phase 2, including dev seed data."
- Phase 3: "Build Phase 3. Add the `ConflictService` placeholder exactly as in §7.1."
- Phase 4: "Build Phase 4."
- Phase 5: "Build Phase 5. Add `AttendanceTokenService` placeholder exactly as in §7.2."
- Phase 6: "Build Phase 6. Add `CertificateSignatureService` placeholder exactly as in §7.3."
- Phase 7: "Build Phase 7 in `frontend/`. Use the real backend API from §8."
- Phase 8: "Build Phase 8."
- Phase 9: "Build Phase 9."
- Phase 10: "Build Phase 10."

**If the agent drifts**
> You added something not in the PRD. Revert it and follow §0 rules 2, 3 and 9.
