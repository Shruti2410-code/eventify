# Eventify

> College event management platform — create events, book venues, track QR-based attendance, and issue verifiable certificates.

---

## Table of Contents

1. [Project overview](#1-project-overview)
2. [Repository structure](#2-repository-structure)
3. [Prerequisites](#3-prerequisites)
4. [Environment setup](#4-environment-setup)
5. [Running the backend](#5-running-the-backend)
6. [Running the frontend](#6-running-the-frontend)
7. [Seed accounts (dev)](#7-seed-accounts-dev)
8. [API documentation](#8-api-documentation)
9. [Camera / QR scanning note](#9-camera--qr-scanning-note)
10. [Build phases](#10-build-phases)

---

## 1. Project overview

Eventify is a college event management platform with two sides:

- **Admin side** — club/society members create events, book venues, run QR-based attendance, and issue certificates.
- **Student side** — students discover events, register, mark attendance by scanning a QR, and download certificates.

---

## 2. Repository structure

```
eventify/
├── backend/          # Spring Boot 3 / Java 21 / Maven
├── frontend/         # Angular (latest stable)
├── docs/
│   └── PRD.md        # Product Requirements Document
├── .env.example      # Environment variable template — copy to .env
├── .gitignore
└── README.md
```

---

## 3. Prerequisites

| Tool | Version |
|---|---|
| Java | 21 (or 17) |
| Maven | 3.9+ |
| MySQL | 8.x (local server) |
| Node.js | 18+ (LTS) |
| Angular CLI | Latest stable |

---

## 4. Environment setup

```bash
# 1. Copy the template
cp .env.example .env

# 2. Edit .env — fill in your real values:
#    DB_PASSWORD   — your MySQL password for the eventify user
#    JWT_SECRET    — at least 32 random characters
#    QR_HMAC_SECRET  — at least 32 random characters
#    CERT_HMAC_SECRET — at least 32 random characters
```

The MySQL database (`eventify`) and user (`eventify`) must already exist.

> **Never commit `.env` to version control.** It is listed in `.gitignore`.

---

## 5. Running the backend

> _To be completed in Phase 1._

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

The backend starts on `http://localhost:8080`.

---

## 6. Running the frontend

> _To be completed in Phase 7._

```bash
cd frontend
npm install
ng serve
```

The frontend starts on `http://localhost:4200`.

---

## 7. Seed accounts (dev)

> _To be populated in Phase 2._

| Role | Email | Password |
|---|---|---|
| SUPER_ADMIN | `admin@eventify.local` | _(set in `application-dev.yml`)_ |
| CLUB_ADMIN | TBD | TBD |
| STUDENT | TBD | TBD |

---

## 8. API documentation

> _Available after Phase 1._

Swagger UI: `http://localhost:8080/swagger-ui.html`
OpenAPI JSON: `http://localhost:8080/v3/api-docs`

---

## 9. Camera / QR scanning note

The browser camera API (`getUserMedia`) requires a **secure context** — either:
- `https://` in production, or
- `http://localhost` in development.

Opening the app on a local network IP (e.g. `http://192.168.x.x:4200`) will block camera access. Use `localhost` or serve over HTTPS.

---

## 10. Build phases

| Phase | Description | Status |
|---|---|---|
| 0 | Repo structure, tooling, `.env.example`, README | ✅ Done |
| 1 | Backend skeleton, schema (Flyway), JPA entities | ⬜ |
| 2 | Authentication, JWT, user admin, seed data | ⬜ |
| 3 | Clubs, venues, events, conflict scaffolding | ⬜ |
| D1 | _(Developer)_ Implement `ConflictService` (§7.1) | ⬜ |
| 4 | Registrations | ⬜ |
| 5 | Attendance (QR image, mark, window, CSV) | ⬜ |
| D2 | _(Developer)_ Implement `AttendanceTokenService` (§7.2) | ⬜ |
| 6 | Certificates (PDF, verify, revoke) | ⬜ |
| D3 | _(Developer)_ Implement `CertificateSignatureService` (§7.3) | ⬜ |
| 7 | Angular foundation (auth, routing, guards) | ⬜ |
| 8 | Angular student pages | ⬜ |
| 9 | Angular admin pages | ⬜ |
| 10 | Hardening, docs, Postman collection | ⬜ |
