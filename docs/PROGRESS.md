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

## Placeholders still active
- `ConflictServiceImpl` — no-op; WARN logged at startup. Developer must implement
  §7.1.
- `VenueBookingRepository.findOverlappingBookings` — signature-only placeholder;
  no real overlap query.
- `EventRepository.existsClubConflict` — a pre-existing query from Phase 1 remains
  in the repository but is not called by `ConflictServiceImpl`. Conflict detection
  is still not wired into the application.
- `AttendanceTokenService` and `CertificateSignatureService` have not been created
  yet (Phase 5/6).

## Build result (Phases 3 + 4)
- Command: `backend\mvnw.cmd -f backend\pom.xml clean verify`
- Result: **BUILD SUCCESS**
- Tests: **58 run, 0 failures, 0 errors, 0 skipped**
- No dependencies were added to `pom.xml`.

## Assumptions / deviations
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
