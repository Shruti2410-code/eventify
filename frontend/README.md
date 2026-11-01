# Eventify frontend

Angular 21 standalone frontend for Eventify. This build covers Phase 7
(authentication and app shell) and Phase 8 (the student experience). Admin pages
are still a placeholder.

## Requirements

- Node.js `^20.19.0`, `^22.12.0`, or `>=24.0.0`.
  - Angular 21 is used because the latest Angular 22 CLI requires Node
    `>=22.22.3`; this project was built and verified with Node 22.16.0.
- npm. If the installed npm 10 fails with
  `Cannot read properties of null (reading 'edgesOut')`, install with
  `npx -y npm@11 install` instead.
- The Spring Boot backend running at `http://localhost:8080`.
  Its CORS configuration must allow the frontend origin
  (`http://localhost:4200` during development).

## Run

```bash
cd frontend
npm install
npm start
```

Then open `http://localhost:4200`.

`npm start` is an alias for `ng serve`; you can also use:

```bash
npx ng serve
```

## Production build

```bash
npm run build
```

The build output is written to `dist/eventify`. The production configuration
replaces `src/environments/environment.ts` with
`src/environments/environment.production.ts`.

## Configuration

- `src/environments/environment.ts` – development; `production: false`.
- `src/environments/environment.production.ts` – production; `production: true`.
- Both currently use `apiBaseUrl: 'http://localhost:8080/api'`. Change this value
  when the API is hosted elsewhere.

The `production` flag also controls the paste-token fallback on the attendance
scan page: the fallback is rendered only when `production` is `false`.

## Camera and QR scanning

The attendance scanner uses `@zxing/ngx-scanner@21.0.0` (with
`@zxing/browser@0.1.5` and `@zxing/library@0.21.3` as peer dependencies). This is
an Angular wrapper that declares Angular 21 peer compatibility, so it is used
instead of driving `@zxing/browser` directly.

Camera access requires a **secure context**: `https://` or `http://localhost`.
When testing from a phone, serve the frontend over HTTPS (or use a trusted
tunnel) and grant camera permission. On `http://localhost` the browser camera API
is available.

## API notes

- JWTs are stored in `localStorage` and attached by an HTTP interceptor as
  `Authorization: Bearer <token>`.
- A `401` response clears the session and redirects to `/login`.
- All API timestamps are UTC ISO strings and are displayed in `Asia/Kolkata`
  (IST). The event date-range filters are converted from IST day boundaries to
  UTC before being sent to the API.
- The backend does not expose `Content-Disposition` through CORS, so certificate
  downloads fall back to `certificate-<code>.pdf` when the header is unavailable.

## Scope

No admin pages are implemented beyond `/admin` placeholder content. Automated
unit tests were not added in Phases 7–8.
