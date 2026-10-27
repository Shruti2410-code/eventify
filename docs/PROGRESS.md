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
