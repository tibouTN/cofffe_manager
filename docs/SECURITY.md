# Security

Target: OWASP ASVS Level 1, aim toward Level 2. This is a progress file, not a claim that the app is “secure”.

## Threat model (sketch)

- **Assets:** accounts, session cookies, menu prices, orders, inventory, reservation calendar, admin actions.
- **Actors:** anonymous visitor, customer, staff, admin, attacker on the same network (local v1).
- **Out of scope for v1 deploy:** internet production, real card data, real SMTP.

## Checklist progress

| Control | Status |
|---|---|
| Secrets not in git (`.env` gitignored, `.env.example` fake, no default passwords in config) | Done (step 2a) |
| DB role is not superuser | Done (step 1). Still open: separate migration user vs runtime user |
| Hibernate cannot change schema | Done (step 1) |
| Actuator locked down to health | Done (step 1), also verified for logged-in users (step 2a) |
| Deny-by-default access rules | Done (step 2a) |
| CSRF protection | Done (step 2a) |
| Session cookie flags | Done (step 2a) |
| CORS allow-list | Done (step 2a) |
| Database not reachable from the network | Done (step 2a, bound to 127.0.0.1) |
| Authentication (accounts, login, password hashing) | Core done (step 2b-1 & 2b-2: `users`, Argon2id, session login/logout/me, admin bootstrap, registration, email verification, password reset + session revocation). Deferred to `docs/WORKFLOW.md` backlog: rate limiting, TOTP 2FA, logout cookie clearing |
| Authorization / IDOR tests | Partial (step 3–4 RBAC on `/api/v1/admin/**`, step 5 RBAC on `/api/v1/staff/orders` + object-level IDOR tests on `/api/v1/orders/{id}` proving customers only see their own orders and never walk-in/other customers' orders. Step 6 adds customer reservation IDOR tests and admin/staff role checks.) |
| Rate limiting | Deferred to `docs/WORKFLOW.md` Security Backlog (Step 10) |
| Security headers / CSP (API) | Done (step 2a). Angular app CSP + `Referrer-Policy: no-referrer` (to protect `?token=` links) still open |
| Dependency scanning in CI | Not started |

### Reservation-specific progress

- Dynamic table CRUD is admin-only at both URL and service-method boundaries.
- Customer reservation reads use `findByIdAndCustomerId`; customer B receives `404` for customer A's reservation.
- Reservation date/time and party-size validation is server-side; Monday closure and future-date rules are enforced in the service.
- The database uses `btree_gist` to reject overlapping table assignments even if concurrent requests race.
- Table seat changes can reassign affected future reservations, but the change is rejected if no suitable available table exists.
- Still open: rate limiting for reservation creation, reservation audit logging, and staff/admin TOTP 2FA.

## Accepted risks (step 2a)

- There are no user accounts yet, so every route except `/actuator/health` answers 401 to everybody. That is intentional.
- Compose still uses development passwords from `.env`. Do not reuse them anywhere else.
- The app database user also runs migrations and can drop tables. Plan: split into a migration user and a restricted runtime user before deployment.
- `Secure` cookies and HSTS depend on HTTPS. Locally the `local` profile turns `Secure` off. When we deploy behind a proxy we must configure forwarded headers so Spring knows the request was HTTPS.
- Session storage is in the app's memory: restarting the app logs everyone out, and it will not work with several app instances. Fine for one small server.
- Verification and password reset links pass the token in the frontend URL query string (`?token=...`). The backend API only accepts those tokens via `POST` JSON bodies, and when the Angular app is added it must serve those routes with `Referrer-Policy: no-referrer` (or switch to a `#token=` URL fragment) so tokens are not leaked via `Referer` headers or web server access logs.
