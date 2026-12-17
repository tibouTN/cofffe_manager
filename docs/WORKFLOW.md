# Project Workflow

This document tracks the build workflow from now on: completed foundation steps, the active feature build order, and the deferred security hardening backlog we will return to before any deployment.

---

## 1. Completed so far

- **Step 1 — Setup, Postgres, Flyway, Actuator health:** Docker Compose (Podman), non-superuser `coffee_app`, Flyway (`V1__app_meta.sql`), `ddl-auto=validate`, `/actuator/health` only, Testcontainers baseline.
- **Step 2a — Security baseline:** Deny-by-default Spring Security filter chain, `HttpOnly` + `SameSite=Lax` session cookie, `csrf.spa()` (`XSRF-TOKEN` / `X-XSRF-TOKEN`), strict CORS allow-list, API CSP (`default-src 'none'`) and security headers.
- **Step 2b-1 — Login, Logout, Admin Bootstrap:** `users` table (`V2__users.sql`), Argon2id hashing, JSON session login with `changeSessionId()`, `GET /api/v1/auth/me`, `POST /api/v1/auth/logout`, `ADMIN` seed from env vars.
- **Step 2b-2 — Registration, Email Verification & Password Reset:** `auth_tokens` table (`V3__auth_tokens_and_session_version.sql`), single-use SHA-256 hashed tokens, Mailpit local SMTP, timing-safe duplicate registration, immediate session invalidation via `session_version` + `SessionValidationFilter`.

---

## 2. Active Build Workflow (From Now On)

Finish each step (code, server-side validation, authorization tests, migrations if needed, `docs/DECISIONS.md`, `docs/LEARNING.md`, `docs/SECURITY.md`) before moving to the next:

1. **Step 3 — Roles & Authorization (`ADMIN`, `STAFF`, `CUSTOMER`)** *(done)*
   - Admin-only user/staff account endpoints (`/api/v1/admin/users`: paginated list, create `STAFF`/`ADMIN`, enable/disable with immediate session revocation and self-disable protection).
   - Enforce both URL rules and `@PreAuthorize` on service methods.
   - Access-control tests proving `401` for anonymous, `403` for `CUSTOMER` and `STAFF`, and `AccessDeniedException` on direct service calls.
2. **Step 4 — Menu & Inventory** *(done)*
   - Menu items with `NUMERIC(12,3)` / `BigDecimal` (TND millimes, scale 3) and simple stock count (`V4__menu_items.sql`).
   - Public read (`GET /api/v1/menu`, `GET /api/v1/menu/{id}`), `ADMIN`-only CRUD + `PATCH /stock` + soft-disable (`DELETE`).
3. **Step 5 — Orders & Server-Side Calculations** *(done)*
   - Staff counter orders (`STAFF` / `ADMIN`, `V5__orders.sql`), server-calculated totals + 7% tax (`HALF_UP`) from DB prices, transactional atomic stock deduction & cancel restoration, staff mark paid at till, customer order history (`CUSTOMER` owns only their own orders — IDOR tested).
4. **Step 6 — Reservations** *(done)*
   - Dynamic admin-managed tables with 1–8 seats and soft removal.
   - Customer reservations for 1–8 people automatically choose a suitable available table.
   - Parties of 9–20 remain `PENDING` until staff assigns one or more tables.
   - 09:00–21:00 (`Africa/Tunis`) 60-minute slots, closed Monday.
   - Postgres `btree_gist` exclusion constraint blocking overlapping bookings even under race conditions.
   - Admin seat changes automatically reassign affected future reservations when a suitable table exists.
5. **Step 7 — Staff Order Queue & Table Management**
   - Live order queue via Server-Sent Events (`STAFF` / `ADMIN`), status transitions, table/reservation view.
6. **Step 8 — Admin Reports & Audit Log**
   - Daily sales, best sellers, inventory usage/cost (server-calculated).
   - Persistent audit log recording who did what and when for admin/staff sensitive actions.
7. **Step 9 — Angular Frontend**
   - Standalone components, strict TypeScript, Angular Material, `HttpClient` XSRF handling, customer / staff / admin areas.
   - Frontend CSP and `Referrer-Policy: no-referrer` (protecting `/verify-email?token=...` and `/reset-password?token=...`).
8. **Step 10 — Security Hardening Pass & Audit**
   - Execute every item in the **Deferred Security Backlog** below.
   - Run OWASP ZAP, Semgrep, SpotBugs + FindSecBugs, OWASP Dependency-Check, `npm audit`, gitleaks, and Playwright security tests, then finalize `docs/SECURITY.md`.

---

## 3. Deferred Security Backlog (Always Return Here)

Core auth works today, and these security controls are intentionally queued so we can build product features first without losing track of them:

| Item | Risk / Standard | Target Trigger |
|---|---|---|
| Rate limiting & temporary login cooldown (`login`, `register`, `resend-verification`, `forgot-password`, `verify-email`, `reset-password`, order/reservation creation) | OWASP A07 / Brute-force & email-bombing | Revisit before Step 9 / Step 10 |
| TOTP 2FA for `ADMIN` and `STAFF` accounts | OWASP A07 / ASVS L2 admin MFA | Revisit in Step 10 (or right after Step 3) |
| Explicitly clear `COFFEE_SESSION` cookie on logout (`CookieClearingLogoutHandler`) | Session hygiene | Revisit in Step 10 |
| Breached-password check on registration / password reset | OWASP ASVS V2.1.7 | Revisit in Step 10 |
| Separate Flyway migration DB user vs least-privilege runtime DB user | OWASP A05 / Least privilege | Revisit before deployment |
| Trusted reverse proxy config (`ForwardedHeaderFilter`, `Secure` cookies, HSTS, trusted IP extraction) | OWASP A02 / A05 | Revisit before deployment |
| Auth token URL fragment (`#token=`) or frontend `Referrer-Policy: no-referrer` | Token leakage via `Referer` / access logs | Revisit in Step 9 (Angular) |
| Springdoc OpenAPI restricted/disabled in non-local profiles | OWASP A05 / Information exposure | When OpenAPI is added |

---

## 4. Per-Step Checklist

For every step in Section 2:
- [ ] Small, understandable changes with new concepts explained
- [ ] Server-side Bean Validation + DB constraints (Flyway migration if schema changes)
- [ ] Server-side `@PreAuthorize` + ownership/IDOR checks + bypass tests
- [ ] Technical decisions logged in [DECISIONS.md](DECISIONS.md)
- [ ] Concepts logged in [LEARNING.md](LEARNING.md)
- [ ] Progress & open risks updated in [SECURITY.md](SECURITY.md)
- [ ] Full test suite passes (`cd backend && ./mvnw test`)
