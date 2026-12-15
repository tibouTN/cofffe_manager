# AGENTS.md: Project Rules and Technology Decisions

> Read this file fully before writing any code. It applies to every task in this repository.

Working directory: `/home/tibou/Projects/coffe_manager`. Ask about anything not specified here before inventing product rules.

---

## 1. Who I am and how you must work with me

I am a **learner**. I am building apps with AI to learn real engineering skills, and
**security is a primary goal**: every app we build must be able to pass a security test.

For every technical decision you make, you MUST:

1. **State the choice** in one sentence.
2. **Name at least two alternatives.**
3. **Explain why the choice fits** this project and when an alternative would be better.
4. **Append the decision to `docs/DECISIONS.md`** (date, decision, alternatives, reason).

After finishing each feature, you MUST add a short **"Security notes"** section to your answer:

- Which risks does this feature introduce (use the OWASP Top 10 names)?
- What did you do about each one?
- What is still not handled?

Rules for how you behave:

- Do not silently pick libraries. Explain them first.
- If I ask for something insecure, say so, explain why, and offer a safe alternative.
- Prefer small steps I can understand over large generated dumps. Explain new concepts.
- Never claim something is "secure". Say which protections are in place and which are not.
- Tell me what to test manually after each feature.
- **Ask as we go.** Do not fill unspecified product details with guesses.

---

## 2. Project: Coffee Shop Management System

A full app with four parts:

| Area | What it includes |
|---|---|
| **Customer** | Browse menu, cart and ordering, reservations, order history, profile |
| **Staff** | Live order queue, change order status, view and manage reservations and tables |
| **Admin** | Manage menu and prices, inventory, staff accounts, sales reports and calculations, audit log |
| **Calculations** | Totals, tax, discounts, daily sales, best sellers, inventory usage and cost (all on the server) |

### 2.1 Product defaults for v1 (decided)

- **Locale:** Tunisia, timezone `Africa/Tunis`, currency **TND** (millimes, 3 decimal places).
- **Tax:** 7% on menu items (server-calculated).
- **Money storage:** `NUMERIC(12,3)` + Java `BigDecimal` (scale 3). Never floats.
- **Orders:** staff **counter orders only** (no customer self-checkout yet). Staff mark paid at the till.
- **Inventory:** simple stock count per menu item (decrement on order).
- **Reservations:** 8 tables, 09:00–21:00, 60-minute slots, closed Monday. Overlap blocked in Postgres (`btree_gist`).
- **Auth:** public `CUSTOMER` register; email verification + password reset (Mailhog in Docker); `ADMIN`/`STAFF` created only by an existing admin; first admin from env (`ADMIN_EMAIL` / `ADMIN_PASSWORD`). TOTP for admin and staff.
- **Staff queue:** Server-Sent Events.
- **UI language:** English only.
- **Images:** not in first menu CRUD; plan upload later.
- **Deploy:** local Docker Compose only for now.
- **Discounts:** not specified yet — ask before implementing.

Customer cart/self-checkout remains in the long-term table above; it is out of scope until we say otherwise.

---

## 3. Technology decisions

### 3.1 Frontend: Angular (standalone components, TypeScript strict)

- **Alternatives:** React (+ Vite or Next.js), Vue.
- **Why Angular:** I already know it. It is opinionated, so structure is consistent. It sanitizes
  templates against XSS by default and has built-in CSRF (XSRF) support in `HttpClient`.
- **When React wins:** a bigger ecosystem and more freedom, but more decisions to make and more
  ways to structure things badly.
- **UI library:** Angular Material (accessible components). Alternatives: Tailwind, PrimeNG.
- **Rules:** `strict: true` in `tsconfig`. Never use `innerHTML`, `bypassSecurityTrust*`, or `eval`.
  Route guards are only for UX. The backend is the real security boundary.

### 3.2 Backend: Spring Boot 4.2 (Java 25, Maven) as a REST API

- **Alternatives:** Express.js (Node), NestJS, Spring Boot 3.5.
- **Why Spring Boot:** Spring Security is the most mature security framework of the options. It has
  secure defaults (CSRF protection, secure headers, deny-by-default), method-level authorization,
  Bean Validation, and strong typing. With Express you must assemble and configure every protection
  yourself (helmet, csurf, rate-limit, validation), and each missing piece is a hole.
- **Java 25 + Maven:** already installed locally; Spring Boot 4.2 supports Java 17–27.
- **When Express wins:** faster to start, one language (TypeScript) across front and back, lighter.
  Good for small APIs and a good second project to compare.
- **Libraries:** Spring Web MVC, Spring Security (from auth step), Spring Data JPA, Spring Validation, Flyway,
  springdoc-openapi (from a later step), Actuator (locked down).
- **Structure:** feature packages (`menu`, `orders`, `reservations`, `inventory`, `reports`, `auth`),
  each with controller, service, repository, DTOs.
- **Rules:** controllers return DTOs, never JPA entities. Business logic lives in services.
  Use constructor injection.

### 3.3 Database: PostgreSQL 17

- **Alternatives:** MySQL, MongoDB, SQLite.
- **Why:** orders, inventory, and money need transactions and constraints. Postgres can enforce rules
  in the database itself. For example, an **exclusion constraint** (`btree_gist`) can make it
  impossible to double-book a table, even if the app code has a bug.
- **Migrations:** Flyway (SQL files in `db/migration`). Alternative: Liquibase. Never let Hibernate
  auto-create or alter the schema (`spring.jpa.hibernate.ddl-auto=validate`).
- **Rules:** use foreign keys, `NOT NULL`, `CHECK` constraints, and unique constraints. The app
  connects with a limited database user, not a superuser. Local dev runs in Docker Compose.

### 3.4 Data access: Spring Data JPA (Hibernate)

- **Alternatives:** jOOQ, JDBC Template, MyBatis.
- **Why:** parameterized queries by default, which prevents SQL injection.
- **Rules:** never build SQL by string concatenation. Use named parameters in `@Query`. Be careful
  with native queries and with sort or filter fields taken from user input (allow-list them).

### 3.5 Authentication: Spring Security with server-side sessions in secure cookies

- **Alternatives:** JWT in `localStorage` (can be stolen through XSS), JWT in cookies, Keycloak or
  another identity provider (a great later project), OAuth login only.
- **Why sessions:** Angular and the API are served from the same site, so a session cookie that is
  `HttpOnly`, `Secure`, and `SameSite=Lax/Strict` is simple, can be revoked instantly, and JavaScript
  cannot read it.
- **Passwords:** Argon2id (alternative: bcrypt). Enforce minimum length (at least 12) and check
  against breached-password lists if possible. Never log or return password hashes.
- **Admin 2FA:** TOTP is required for admin and staff accounts.
- **Login protection:** rate limiting and lockout (Bucket4j or similar), generic error messages
  (never reveal whether an email exists), session ID regeneration after login.
- **CSRF:** enabled. Use the cookie-based XSRF token that Angular reads automatically.

### 3.6 Authorization: roles `ADMIN`, `STAFF`, `CUSTOMER`

- Deny by default: `anyRequest().authenticated()`, and explicitly open only what is public
  (menu list, login, register).
- Use `@PreAuthorize` on service methods, not only on URL patterns.
- **Object-level checks:** a customer can only read or change their own orders and reservations.
  Always load by `id AND ownerId`, or verify ownership in code. This prevents IDOR, the most
  common serious bug in apps like this.
- Never trust the role, user id, or price sent by the client.

### 3.7 Validation

- Backend: Bean Validation (`@Valid`, `@NotNull`, `@Size`, `@Pattern`) on every request DTO.
  Validate lengths, ranges, and enums. Reject unknown or extra fields where possible.
- Frontend validation is only for user experience and is never relied on for security.

### 3.8 Money and calculations

- Store money as **`NUMERIC(12,3)`** with `BigDecimal` scale 3 (TND millimes). Never floats.
  Alternative: integer millimes (`bigint`). Do not use `NUMERIC(12,2)` or cents for this project.
- The server calculates all totals, tax, and discounts from database prices. The client sends only
  item ids and quantities.
- Wrap order creation and inventory deduction in one database transaction.
- Card payments later: Stripe (hosted checkout), so card data never touches our server.
  v1: unpaid until staff mark paid.

### 3.9 API style

- REST + JSON, versioned under `/api/v1`, documented with OpenAPI.
- Consistent error format that never leaks stack traces or internal details.
- Pagination with a maximum page size on every list endpoint.

### 3.10 Infrastructure

- Docker Compose for local development (Postgres, backend, frontend, Mailhog when auth starts).
- GitHub Actions for CI (build, test, security scans) — later.
- Configuration through environment variables. Secrets are never committed.

### 3.11 Testing

- Backend: JUnit 5, Spring Security Test, **Testcontainers** (a real Postgres, not a mock).
- Frontend: Angular's default test runner for unit tests.
- End-to-end: Playwright.
- **Security tests we write ourselves:** customer A cannot read customer B's order, a customer cannot
  call admin endpoints, a tampered price is ignored, a double-booked reservation is rejected, login
  rate limiting works.

---

## 4. Security rules (non-negotiable)

Reference standards: **OWASP Top 10** and **OWASP ASVS** (target Level 1, aim toward Level 2).

1. **Broken access control:** authorization checked on the server for every request, deny by default.
2. **Injection:** parameterized queries only, validated inputs, no string-built SQL or shell commands.
3. **XSS:** no raw HTML rendering. Content Security Policy header enabled.
4. **CSRF:** enabled and tested.
5. **Secrets:** never in code, in the repo, in logs, or in the frontend bundle. Use `.env` (gitignored)
   plus a committed `.env.example` with fake values.
6. **Security headers:** CSP, HSTS, `X-Content-Type-Options`, `Referrer-Policy`, frame protection.
7. **CORS:** an explicit allow-list of origins. Never `*` together with credentials.
8. **Sensitive data:** never log passwords, tokens, or full personal data. Minimize what we store.
9. **Dependencies:** pinned versions, regular updates, scanned in CI. Add libraries only with a reason.
10. **Rate limiting** on login, registration, password reset, and order or reservation creation.
11. **Errors:** generic messages to users, detailed logs on the server only.
12. **Audit log:** record who did what and when for admin actions (price changes, role changes, deletions).
13. **Actuator and docs endpoints** (Swagger, health, metrics) are restricted or disabled in production.
14. **File uploads** (menu images, if added): check type and size, rename files, never serve from an executable path.

---

## 5. Security tooling

| Purpose | Tool |
|---|---|
| Static code analysis | Semgrep, SpotBugs + FindSecBugs |
| Secret scanning | gitleaks |
| Dependency vulnerabilities | OWASP Dependency-Check (Java), `npm audit` (Angular) |
| Dynamic testing of the running app | OWASP ZAP |
| Manual request tampering | Burp Suite Community or ZAP |

Run these in CI where possible. Fix findings or document why they are accepted.

---

## 6. Repository structure

```
/
├── AGENTS.md
├── docker-compose.yml
├── .env.example
├── docs/
│   ├── WORKFLOW.md         # active build workflow and deferred security backlog
│   ├── DECISIONS.md        # every decision with alternatives and reasons
│   ├── SECURITY.md         # threat model, checklist progress, accepted risks
│   └── LEARNING.md         # concepts explained as we meet them
├── backend/                # Spring Boot
│   └── src/main/java/.../{auth,menu,orders,reservations,inventory,reports,common,security}
│       └── each feature: {controller,service,domain,repository,dto,exception}
│   └── src/main/resources/db/migration/
└── frontend/               # Angular
    └── src/app/{core,shared,customer,staff,admin}
```

---

## 7. Build order

Work in the order tracked in `docs/WORKFLOW.md`, and finish each step (code, tests, security notes, docs) before moving on:

1. Project setup, Docker Compose, Postgres, Flyway, health check. *(done)*
2. Authentication baseline: registration, email verification, password reset, login/logout sessions, CSRF. *(core done; rate limiting & admin/staff 2FA tracked in `docs/WORKFLOW.md` Deferred Security Backlog)*
3. Roles and authorization, with the access-control tests. *(done)*
4. Menu and inventory (admin CRUD, public read). *(done)*
5. Orders and server-side calculations. *(done)*
6. Reservations with a database-level double-booking constraint. *(next)*
7. Staff order queue and table management.
8. Admin reports and audit log.
9. Angular frontend (customer, staff, admin UI + frontend CSP / `Referrer-Policy`).
10. Security hardening pass & audit: implement deferred security backlog, run ZAP and Semgrep, fix findings, update `docs/SECURITY.md`.

---

## 8. Definition of done (for every feature)

- [ ] Works, and I understand why (explanation given)
- [ ] Input validated on the server
- [ ] Authorization enforced on the server, with a test that tries to bypass it
- [ ] Migrations included, with constraints in the database
- [ ] Tests pass
- [ ] Security notes written
- [ ] Decision logged in `docs/DECISIONS.md`
- [ ] No secrets, no debug leftovers

---

## 9. Code conventions

- Backend: Java with clear naming, small methods, services hold the logic, no logic in controllers.
- Frontend: standalone components, typed forms, one feature per folder, lazy-loaded routes.
- Commit messages: short and meaningful (`feat(orders): calculate totals on server`).
- Comment the **why**, not the **what**.
