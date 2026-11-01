# Eventify — Progress

## Phase 2: Authentication and security (completed)

### Built

**DTOs** (`com.eventify.dto.request` / `com.eventify.dto.response`)
- `RegisterRequest` — Bean Validation: all fields required, password 8–72 chars with at
  least one letter and one digit, year of study 1–5.
- `LoginRequest`
- `RoleUpdateRequest`, `ActiveUpdateRequest`
- `AuthResponse` (`tokenType` fixed to `"Bearer"`)
- `UserDto` with nested `ClubMembership` (`clubId`, `clubName`, `memberRole`)
- `PageResponse<T>` matching the PRD §8.1 paged shape

**Services**
- `AuthService`
  - `register` — student-only, trims/lowercases email, rejects duplicate email/roll
    number with the existing exceptions, BCrypt-hashes the password, returns `AuthResponse`.
  - `login` — same `InvalidCredentialsException` for unknown email, wrong password and
    inactive user.
  - `me` — resolves the current user from the security context.
- `UserService` — paged user list with optional `role` and `q` filters (name/email/roll
  number, case-insensitive), page size clamped to 100, default 10; role and active updates.
- `UserMapper` — maps `User` + `club_members` to `UserDto` without exposing the password hash.

**Controllers**
- `AuthController` — `POST /api/auth/register` (201), `POST /api/auth/login`,
  `GET /api/auth/me`.
- `UserController` — `GET /api/users`, `PATCH /api/users/{id}/role`,
  `PATCH /api/users/{id}/active`; SUPER_ADMIN only via `@PreAuthorize`.

**Security**
- `SecurityConfig` replaced: stateless sessions, CSRF disabled, BCrypt encoder,
  `@EnableMethodSecurity`, JWT filter before `UsernamePasswordAuthenticationFilter`,
  JSON 401 via `JwtAuthEntryPoint`, JSON 403 (`FORBIDDEN`) access-denied handler,
  CORS from `FRONTEND_BASE_URL` (default `http://localhost:4200`), and a
  `UserDetailsService` that loads by email into `EventifyUserDetails`.
- Public paths: `POST /api/auth/register`, `POST /api/auth/login`, `/api/public/**`,
  Swagger UI paths and `/v3/api-docs/**`. Everything else requires authentication.
- `OpenApiConfig` already contained the Bearer JWT security scheme from Phase 1, so it
  was left unchanged.

**Repository**
- `UserRepository` gained `findByRole`, `searchByQuery` and `searchByRoleAndQuery`
  (case-insensitive name/email/roll number search).

**Dev seed data**
- `DevDataSeeder` (`@Profile("dev")`, `CommandLineRunner`, idempotent).
- Password comes from `eventify.seed.password` in `application-dev.yml`
  (default `ChangeMe123`, overridable with `SEED_PASSWORD`); no hashes in SQL.
- Seeded accounts (all share the dev seed password):
  - `admin@eventify.local` — SUPER_ADMIN
  - `clubadmin@eventify.local` — CLUB_ADMIN, ADMIN member of Tech Club
  - `student1@eventify.local` — STUDENT (roll `STUDENT001`)
  - `student2@eventify.local` — STUDENT (roll `STUDENT002`)
- Seeded clubs: Tech Club, Cultural Club.
- Seeded venues: Seminar Hall A (100), Main Auditorium (250), Open Air Theatre (500).

**Tests**
- `AuthServiceTest` — pure Mockito, no database/Docker: register success, duplicate
  email, duplicate roll number, login success, wrong password, inactive user.

### Build result
- Command: `backend\mvnw.cmd -f backend\pom.xml clean verify`
- Result: **BUILD SUCCESS**
- Tests: **6 run, 0 failures, 0 errors, 0 skipped**
- No dependencies were added to `pom.xml`.

### Not tested
- Application startup against MySQL, Flyway migration and Hibernate `validate`
  (the application was intentionally not started and no database was used).
- End-to-end HTTP calls for register/login/me and the three user-admin endpoints.
- Real JWT generation/validation, BCrypt hashing and the JWT filter against a live
  request (the unit tests mock `JwtService` and `PasswordEncoder`).
- 401/403 JSON responses, CORS behaviour and Swagger UI "Authorize".
- `DevDataSeeder` idempotency against a real database (logic reviewed only).
- Repository query methods and pagination/sorting against MySQL.

---

## Phase 3: Clubs, venues, events + conflict scaffolding (completed)

### Built

**DTOs**
- Request: `ClubRequest`, `ClubMemberRequest`, `VenueRequest`, `EventRequest`,
  `CancelEventRequest` (optional `reason`, accepted but not persisted because the
  PRD schema has no cancellation-reason column).
- Response: `ClubDto`, `VenueDto`, `EventDto` (with `registeredCount`,
  `myRegistrationStatus`, `registrationOpen`), `RegistrationDto`, and
  `AvailabilitySlotDto` (`eventId`, `title`, `startTime`, `endTime`).

**Clubs** (`/api/clubs`)
- Active-only unpaged list, get by id, create/update/activate (SUPER_ADMIN).
- Member list for SUPER_ADMIN or that club's ADMIN; add/remove for SUPER_ADMIN.
- Service-layer ownership: a CLUB_ADMIN must be an `ADMIN` member of the club.

**Venues** (`/api/venues`)
- Active-only unpaged list, get by id, create/update/activate (SUPER_ADMIN).
- `GET /{id}/availability?date=YYYY-MM-DD`: ACTIVE bookings intersecting that day,
  with the date interpreted in `Asia/Kolkata` and times returned as UTC `Instant`s.

**Events** (`/api/events`, lifecycle §6.1, validation §6.2)
- Create as DRAFT, update DRAFT/PUBLISHED, delete DRAFT only, publish, cancel,
  complete.
- Public list returns only PUBLISHED/COMPLETED with filters `q`, `clubId`,
  `category`, `venueId`, `from`, `to`, `upcoming` and pagination.
- `/manage` lists all statuses for SUPER_ADMIN, or only clubs where the
  CLUB_ADMIN is an ADMIN member (`status`, `clubId` filters).
- `GET /{id}` returns 404 to students/non-owning users for non-public events.
- Create/update/publish enforce duration, future-start (create/publish), deadline,
  capacity, active venue/club, and `capacity <= venue.capacity`.
- Publish and update-of-published call `ConflictService`, then create/update the
  ACTIVE `venue_bookings` row in the same transaction. Cancel sets the booking to
  CANCELLED. Published events cannot change club.
- `EventAutoCompleteScheduler` uses
  `eventify.scheduler.auto-complete-cron` from `EventifyProperties` and sets
  PUBLISHED events with `end_time < now` to COMPLETED. Scheduling is enabled by
  `SchedulingConfig` (`@EnableScheduling`).

**Conflict scaffolding (§7.1)**
- `ConflictService` interface exactly as specified.
- `ConflictServiceImpl` with NO-OP bodies marked `// TODO(DEV): implement per PRD §7.1`
  and a startup WARN log.
- `VenueBookingRepository.findOverlappingBookings` is a signature-only placeholder
  (default body throws `UnsupportedOperationException`) with a TODO comment; no
  overlap query was implemented. The venue availability query is separate and is
  implemented because it is an endpoint requirement, not conflict detection.

**Phase 3 tests**
- `EventServiceTest` (25) — creation validation, lifecycle transitions, booking
  creation/cancellation, update-of-published conflict calls, delete rules,
  visibility and club-admin ownership rejection.
- `ClubAccessServiceTest` (6) — SUPER_ADMIN vs CLUB_ADMIN/ADMIN/MEMBER/STUDENT
  ownership rules and managed-club filtering.
- `EventAutoCompleteSchedulerTest` (2) — auto-completion and no-op path.
- `VenueServiceTest` (1) — Asia/Kolkata day boundaries and ACTIVE slot mapping.

### Not tested (Phase 3)
- Application startup against MySQL, Flyway/Hibernate `validate`, and actual
  execution of the new JPQL search/availability queries.
- Cron resolution of `#{@eventifyProperties.scheduler.autoCompleteCron}` in a real
  Spring context and the scheduled job running against a database.
- End-to-end HTTP behaviour, Bean Validation responses, and Swagger visibility.
- Real pessimistic locking/concurrency for conflict detection (developer-owned).
- Availability against real `venue_bookings` rows and time-zone conversion at DST
  boundaries (India has no DST, so this is low risk).

## Phase 4: Registrations (completed)

### Built
- `POST /api/events/{id}/register` (STUDENT), `DELETE /api/events/{id}/register`
  (STUDENT), `GET /api/me/registrations` (STUDENT, paged, optional `status`), and
  `GET /api/events/{id}/registrations` (club ADMIN or SUPER_ADMIN, paged).
- Rules enforced in `RegistrationService`:
  - student role only; event must be PUBLISHED and now must be before both
    `registration_deadline` and `start_time`;
  - capacity check with `EventRepository.findByIdForUpdate` (`PESSIMISTIC_WRITE`
    on the event row) before counting/inserting;
  - duplicate REGISTERED → `ALREADY_REGISTERED`;
  - overlapping REGISTERED event → `STUDENT_SCHEDULE_CONFLICT`;
  - full event → `EVENT_FULL`;
  - cancel allowed until `start_time`; re-registration reuses the same row and
    clears `cancelled_at`.
- Admin registrant list checks club ownership in the service layer.
- `RegistrationMapper` maps the §8.4 `RegistrationDto` shape without exposing
  passwords.

### Tests (Phase 4)
- `RegistrationServiceTest` (18) — eligible registration, non-student rejection,
  missing/unpublished event, deadline/start cutoffs, duplicate, capacity,
  schedule clash, cancelled-row reuse, cancel before/after start, not-registered,
  filtered own list, and admin ownership/list checks.

### Not tested (Phase 4)
- Race safety against a real database (the pessimistic lock is mocked in unit
  tests; no concurrent integration test was run).
- Real JPQL execution of the schedule-clash and paged registration queries.
- End-to-end HTTP register/cancel/list flows and Swagger visibility.

## Phase 5: Attendance (completed)

### Built
- `AttendanceTokenService` interface exactly as PRD §7.2 plus
  `AttendanceTokenServiceImpl` placeholder: `generate` returns `"DEV-" + eventId`,
  `validate` parses that and returns the id with no expiry, and a WARN is logged at
  startup. The placeholder does not read `QR_HMAC_SECRET`.
- `GET /api/events/{id}/attendance/qr` — club ADMIN of the event's club or
  SUPER_ADMIN; event must be PUBLISHED. Returns `AttendanceQrResponse` with the
  token, a ZXing-rendered PNG as raw Base64, `expiresAt` (end of the current
  rotation window) and `refreshInSeconds` from
  `eventify.attendance.qr-rotation-seconds`.
- `POST /api/attendance/mark` (STUDENT) — validates the token, requires a
  PUBLISHED event and a `REGISTERED` registration, enforces the configurable
  attendance window, and inserts `QR` attendance idempotently (returns the
  existing row if present). The student always comes from the JWT.
- `POST /api/events/{id}/attendance/manual` — club ADMIN/SUPER_ADMIN; event must
  be PUBLISHED or COMPLETED; the target user must have a `REGISTERED`
  registration; creates `MANUAL` attendance with `marked_by`.
- `GET /api/events/{id}/attendance` — club ADMIN/SUPER_ADMIN; returns
  `registeredCount`, `attendedCount` and a paged `AttendanceDto` list.
- `GET /api/me/attendance` (STUDENT) — paged own attendance history.
- `GET /api/events/{id}/attendance/export` — CSV download with columns
  `name,roll number,department,year,email,marked_at,method`; values are quoted
  when needed, quotes are doubled, and cells starting with `=`, `+`, `-` or `@`
  are prefixed with `'` to prevent formula injection.

### Tests (Phase 5)
- `AttendanceServiceTest` (17) — QR generation, PUBLISHED-only rule, club
  ownership, unregistered/cancelled student rejection, window closed before and
  after, idempotent QR mark, QR insert contents, manual mark (PUBLISHED and
  COMPLETED), DRAFT rejection, manual unregistered rejection, summary counts,
  own history and CSV export.
- `CsvUtilsTest` (8) — null/plain values, commas, quotes, CR/LF, all four
  formula triggers and combined formula+comma/quote cases.

## Phase 6: Certificates (completed)

### Built
- `CertificateSignatureService` interface exactly as PRD §7.3 plus
  `CertificateSignatureServiceImpl` placeholder: `newCode` returns a random UUID,
  `sign` returns `"DEV"`, `verify` returns true, and a WARN is logged at startup.
  The placeholder does not read `CERT_HMAC_SECRET`.
- `POST /api/events/{id}/certificates/generate` — club ADMIN/SUPER_ADMIN; event
  must be COMPLETED; certificates are created only from `attendance` rows,
  idempotently, returning `{created, alreadyExisted}`. Registered-but-absent
  students are never considered.
- `GET /api/events/{id}/certificates` (club ADMIN/SUPER_ADMIN, paged) and
  `GET /api/me/certificates` (STUDENT, paged).
- `POST /api/certificates/{id}/revoke` — club ADMIN/SUPER_ADMIN; sets `REVOKED`,
  `revoked_at` and `revoked_reason`.
- `GET /api/certificates/{id}/download` — owner, club ADMIN of the event's club
  or SUPER_ADMIN. A student cannot download a REVOKED certificate or another
  student's certificate. PDF is rendered on demand with OpenPDF, A4 landscape,
  including title, student name, roll number, event title, club, event date,
  venue, issue date, certificate code text, a ZXing QR for
  `{FRONTEND_BASE_URL}/verify/{code}?sig={sign(code)}`, and the footer
  `Verify at {FRONTEND_BASE_URL}/verify`.
- `GET /api/public/certificates/verify/{code}?sig=...` — public. Invalid
  signature or unknown code returns HTTP 200 with `valid=false` and null fields;
  a known certificate returns `valid=true` with its `ISSUED`/`REVOKED` status.
  Email and roll number are never included.

### Tests (Phase 6)
- `CertificateServiceTest` (16) — attendees-only generation, COMPLETED-only rule,
  club ownership, idempotent generation, listing, revoke, download permissions
  (owner, revoked owner, other student, club admin, SUPER_ADMIN), and public
  verification for issued/revoked/unknown/bad-signature/missing-signature.
- `CertificatePdfServiceTest` (1) — renders a non-empty A4-landscape PDF with the
  OpenPDF/ZXing stack.

## Placeholders still active
- `ConflictServiceImpl` — no-op; WARN logged at startup. Developer must implement
  §7.1.
- `VenueBookingRepository.findOverlappingBookings` — signature-only placeholder;
  no real overlap query.
- `EventRepository.existsClubConflict` — a pre-existing query from Phase 1 remains
  in the repository but is not called by `ConflictServiceImpl`. Conflict detection
  is still not wired into the application.
- `AttendanceTokenServiceImpl` — `"DEV-" + eventId`, no HMAC/expiry/rotation;
  WARN logged at startup. Developer must implement §7.2.
- `CertificateSignatureServiceImpl` — UUID code, `"DEV"` signature, `verify`
  always true; WARN logged at startup. Developer must implement §7.3.

## Build result (Phases 5 + 6)
- Command: `backend\mvnw.cmd -f backend\pom.xml clean verify`
- Result: **BUILD SUCCESS**
- Tests: **100 run, 0 failures, 0 errors, 0 skipped** (58 existing + 42 new)
- Dependencies added: `com.google.zxing:core:3.5.4`,
  `com.google.zxing:javase:3.5.4`, `com.github.librepdf:openpdf:2.0.3`.

## Not tested (Phases 5 + 6)
- Application startup against MySQL, Flyway migration and Hibernate `validate`
  (the application was intentionally not started and no database was used).
- Real HTTP calls for every new endpoint, Bean Validation error shapes, security
  annotations, CORS and Swagger visibility.
- Real JPQL execution of the new attendance list/export repository methods.
- Scanning the generated QR images with a camera or decoding the QR embedded in
  the PDF (tests only check the PNG signature and that a PDF is produced).
- Visual layout of the PDF and font rendering of non-ASCII names.
- Real HMAC token expiry/rotation and certificate signature verification
  (developer-owned placeholders).
- Concurrent double-mark/double-generate race behaviour; the unique DB
  constraints are the final guard, but no concurrent integration test was run.

## Assumptions / deviations (Phases 5 + 6)
- `AttendanceQrResponse.qrImageBase64` is the raw Base64 PNG (no
  `data:image/png;base64,` prefix).
- `AttendanceQrResponse.expiresAt` is the end of the current rotation window
  computed from `qr-rotation-seconds`.
- The attendance list response is a flattened object:
  `{registeredCount, attendedCount, content, page, size, totalElements, totalPages}`
  so the paged part keeps the PRD §8.1 shape.
- Manual attendance is idempotent too: if a row already exists it is returned
  unchanged, matching PRD §6.5.
- Event-not-published attendance operations use `INVALID_EVENT_STATE` (409);
  certificate generation on a non-COMPLETED event uses
  `CERTIFICATE_NOT_ELIGIBLE` (403), as listed in PRD §8.2.
- `VerifyCertificateResponse.eventDate` is the event `startTime` as an ISO-8601
  UTC `Instant`; the PDF displays dates in `Asia/Kolkata`.
- A revoked certificate verifies as `valid=true` with `status=REVOKED`; only an
  unknown code or bad/missing signature produces `valid=false`.
- PDF QR/signature URLs use `FRONTEND_BASE_URL` with trailing slashes removed.
- `CertificateDto` always includes the user summary, including in the student's
  own list, because §8.4 defines one `CertificateDto`.


## Assumptions / deviations (Phases 2–4)
- Club member list returns existing `UserDto` entries because PRD §8.4 defines no
  separate club-member DTO.
- `cancel` accepts the optional `{ "reason": "..." }` body, but the reason is only
  logged; there is no schema column for it.
- `registrationOpen` is true only for PUBLISHED events before deadline/start with
  remaining capacity.
- Event `from`/`to` filters accept ISO-8601 `Instant` values (UTC).
- DRAFT updates do not require a future start; future start is required at create
  and publish time, as written in §6.2.
- The overlap lookup placeholder is a `default` method that throws so the Spring
  context can still start without a derived-query property resolution error.

## Phase 7 + 8: Angular frontend (completed)

### Built

**Tooling and configuration**
- Angular 21.2 application created directly in `frontend/` with standalone
  components, routing and SCSS. `frontend/.gitkeep` was removed.
  - Angular CLI/build `21.2.29`; core/common/forms/router `21.2.25`;
    Material/CDK `21.2.14`.
- Angular Material prebuilt `azure-blue.css` theme; responsive CSS for phone,
  tablet and desktop.
- `src/environments/environment.ts` and `environment.production.ts` with
  `apiBaseUrl: http://localhost:8080/api` and a `production` flag. The production
  configuration replaces the development environment file.
- `@zxing/ngx-scanner@21.0.0` for QR scanning, with its peer dependencies
  `@zxing/browser@0.1.5` and `@zxing/library@0.21.3`.
- `frontend/README.md` documents run/build commands, the secure-context camera
  requirement and the scanner choice.

**Core foundation**
- Typed models mirroring the backend DTOs, enums and `PageResponse<T>`; no
  entities are used by the frontend.
- `AuthService` with `login`, `register`, `logout`, `me`, a current-user signal,
  localStorage JWT storage wrapped in try/catch, and session restore through
  `GET /api/auth/me` in an app initializer.
- `authInterceptor` attaches `Authorization: Bearer <token>`.
- `errorInterceptor` reads the backend `code`, `message` and `fieldErrors` and
  shows a Material snackbar. A `401` clears the session and redirects to
  `/login`; login/register validation failures are shown in-page.
- `authGuard` and `roleGuard(roles[])`.
- Role-based toolbar/navigation shell with desktop and mobile menus and logout.
- Login redirects students to `/events` and admins to `/admin`.
- `/admin` placeholder only; Phase 9 admin pages are not implemented.
- Shared confirmation dialog/service for destructive actions.

**Public pages**
- `/login` and `/register` with Reactive Forms and backend-matching validation
  (name/email/roll/department/not-blank and size rules; password 8–72 characters
  with at least one letter and one digit; year 1–5).
- `/verify/:code` reads `sig` from the query string and calls
  `GET /api/public/certificates/verify/{code}?sig=...` without a login.
  - INVALID when `valid=false`.
  - REVOKED when `status=REVOKED`, even when `valid=true`.
  - VALID only when `valid=true` and `status=ISSUED`.
  - Shows holder, event, club, event date and issued date when present.

**Student pages (role STUDENT)**
- `/events`: paged list with `q`, club, category, date-range and upcoming
  filters; clubs loaded from `GET /api/clubs`; cards show title, club, venue,
  IST date/time and seats left; loading, error and empty states.
- `/events/:id`: event detail with Register/Cancel actions, disabled reasons,
  `registrationOpen`/`myRegistrationStatus` use, capacity and deadline checks,
  confirmation before cancellation, and backend errors shown with their code
  (including `STUDENT_SCHEDULE_CONFLICT`, `EVENT_FULL`, `ALREADY_REGISTERED`).
- `/my/registrations`: upcoming/past tabs, cancellation with a confirmation
  dialog, separate loading/empty states and paging.
- `/attendance/scan`: camera QR scanner posting `{ token }` to
  `POST /api/attendance/mark`, with per-code messages for `NOT_REGISTERED`,
  `ATTENDANCE_WINDOW_CLOSED`, `QR_INVALID` and `QR_EXPIRED`. A paste-token
  fallback is rendered only when `environment.production` is false, and the
  secure-context requirement is explained in the UI.
- `/my/certificates`: status badges, authenticated blob download through
  `GET /api/certificates/{id}/download`, browser download trigger, and no
  download button for `REVOKED` certificates. Loading/empty states included.
- All API UTC timestamps are formatted in `Asia/Kolkata`; date filters are
  converted from IST day boundaries to UTC ISO before sending.

### Build result (Phases 7 + 8)

- Command: `cd frontend` then `npm run build`.
- Result: **BUILD SUCCESS**.
- Output: `frontend/dist/eventify`.
- Initial bundle: ≈487.8 kB raw / ≈125.6 kB estimated transfer. The scanner is a
  lazy chunk of ≈460.8 kB raw / ≈92.6 kB estimated transfer. No build warnings.
- No unit tests were added, and no testing library was installed beyond the
  Angular CLI scaffold defaults.

### Not tested (Phases 7 + 8)

- Real HTTP integration against the running backend (the backend was not
  started), including CORS, JWT expiry, login for all three roles and actual
  registration/attendance/certificate flows.
- Camera QR scanning on a real phone or webcam, camera permission prompts and
  QR decoding in different browsers.
- Actual PDF download and opening of the downloaded certificate.
- Browser storage-unavailable/private-mode behaviour and automatic token
  refresh (the backend issues no refresh token).
- Visual responsiveness on physical devices; only CSS breakpoints were
  implemented.
- No dev server was started, no backend was started or modified, and no git
  commands were run.

### Backend mismatches / deviations (Phases 7 + 8)

- **Angular version:** the latest Angular 22 CLI requires Node `>=22.22.3`, but
  the installed Node is `22.16.0`. The project therefore uses the latest
  Angular 21 line (`21.2.x`), which supports Node 22.12+; Angular Material and
  the scanner versions were checked against Angular 21.
- **My registrations:** the backend exposes `GET /api/me/registrations` with a
  `status` filter and registered-at sorting, but no upcoming/past filter and no
  event-time sort. The frontend requests all active (`status=REGISTERED`)
  registrations (page size 100, following every page) and splits them by event
  `startTime` locally. Cancelled registrations are therefore not shown in this
  list; only active registrations are displayed.
- **Venue filter:** the backend event list accepts `venueId`, but the PRD's
  student UI only lists club, category, date range and upcoming, so no venue
  filter is exposed.
- **Certificate filename:** the backend sends `Content-Disposition`, but the
  backend CORS configuration exposes only `Authorization`. The browser therefore
  cannot read the filename; downloads fall back to
  `certificate-<certificateCode>.pdf`.
- **Revoked verification:** the backend returns `valid=true` with
  `status=REVOKED` for a revoked certificate (and `valid=false` only for an
  unknown code or bad/missing signature). The frontend follows the PRD and
  labels that response REVOKED, not VALID.
- **Registration availability:** `registrationOpen` is true only for PUBLISHED
  events before the registration deadline/start with remaining capacity. The
  detail page also re-checks status, capacity and current time locally so it can
  show a specific disabled reason; the backend remains the final authority.
- **npm install workaround:** npm 10.9.2 failed on this scaffold with
  `Cannot read properties of null (reading 'edgesOut')`; dependencies were
  installed with `npx -y npm@11 install`. `npm run build` works with the
  installed npm.
- `@angular/animations` is not installed because Angular Material 21 does not
  peer-depend on it.

