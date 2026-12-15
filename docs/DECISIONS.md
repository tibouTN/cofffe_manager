# Decisions

Format: date, decision, alternatives, reason.

## 2026-12-13 — Java 25 + Maven + Spring Boot 4.2.0

- **Decision:** Backend is Java 25, built with Maven, on Spring Boot 4.2.0 (`spring-boot-starter-webmvc`).
- **Alternatives:** Java 21 (previous LTS); Gradle; Spring Boot 3.5.x; Quarkus; Express/Nest.
- **Why:** Java 25 and Maven are already on this machine. Spring Boot 4.2 supports Java 17–27 and matches “latest” while keeping Spring Security, JPA, and Validation. Gradle is equally valid but adds a second build tool to learn. Spring Boot 3.5 has more blog posts; use it if 4.x APIs get in the way of learning. Express is faster to start but weaker defaults for a security-first project.

## 2026-12-13 — PostgreSQL 17 in Docker, app user is not a superuser

- **Decision:** Official `postgres:17-alpine` image. Superuser `postgres` only for init. App connects as `coffee_app`.
- **Alternatives:** Postgres 16; install Postgres on the host; SQLite; MySQL.
- **Why:** Docker matches the repo rules and is disposable. A non-superuser limits damage if the app is compromised (least privilege). Host install is fine later; SQLite cannot enforce exclusion constraints the same way.

## 2026-12-13 — Flyway SQL migrations, Hibernate `ddl-auto=validate`

- **Decision:** Schema changes only via Flyway SQL under `backend/src/main/resources/db/migration`. Hibernate never creates or alters tables.
- **Alternatives:** Liquibase; Hibernate `update`; jOOQ generation from the DB.
- **Why:** SQL migrations are reviewable and match production. `validate` fails the app if code and DB drift. `update` hides mistakes and is unsafe for production. Liquibase is equivalent; Flyway is simpler XML/YAML-free SQL.

## 2026-12-13 — Money as `NUMERIC(12,3)` / `BigDecimal`

- **Decision:** TND millimes use three decimal places, not cents and not `NUMERIC(12,2)`.
- **Alternatives:** Integer millimes (`bigint`); `NUMERIC(12,2)`; floating point.
- **Why:** Tunisia’s dinar has millimes. Floats break money. Integer millimes are slightly safer against rounding bugs; `BigDecimal` is easier to read while learning. Revisit if rounding rules get messy.

## 2026-12-13 — Actuator health only

- **Decision:** Expose `/actuator/health` (including a DB check). Do not expose metrics, env, or heapdump.
- **Alternatives:** Custom `/api/v1/health`; Spring Boot Admin; no health endpoint.
- **Why:** Actuator is the usual ops probe. Custom JSON under `/api/v1` is clearer for a public API later if we hide Actuator entirely. Env/beans endpoints leak configuration (A09 Security Logging/Monitoring failures and information disclosure).

## 2026-12-13 — Testcontainers Postgres for backend tests

- **Decision:** `@ServiceConnection` + `PostgreSQLContainer` so tests run Flyway against a real database.
- **Alternatives:** H2; mocked repositories; a shared local Postgres.
- **Why:** H2 is not Postgres (types, constraints, `btree_gist`). A shared DB makes tests order-dependent. Testcontainers needs Docker, which we already use for Compose.

## 2026-12-13 — Podman instead of Docker on Fedora

- **Decision:** Run containers with Podman (`podman-docker` gives the `docker` command, `podman-compose` runs the compose file).
- **Alternatives:** Docker Engine from Docker's own repository; Docker Desktop; install PostgreSQL directly on the host.
- **Why:** Fedora ships Podman. It is rootless by default (containers run as your user, so a container escape lands as an unprivileged user, not root) and has no always-running root daemon. Docker is more common in tutorials and CI. The compose file and Dockerfile work with both.

## 2026-12-13 — Network exposure: bind published ports to 127.0.0.1

- **Decision:** `127.0.0.1:5432:5432` and `127.0.0.1:8080:8080` in `docker-compose.yml`.
- **Alternatives:** `5432:5432` (all interfaces); not publishing Postgres at all (backend reaches it on the compose network).
- **Why:** The default publishes on every network interface, so anyone on the same Wi-Fi can try to reach the database. Not publishing Postgres at all is the strictest option, but then you cannot inspect the database with a tool like DBeaver. Revisit before deployment.

## 2026-12-13 — No default credentials in the base config; profile `local` for development

- **Decision:** `application.yml` has no datasource. `application-local.yml` reads `DB_URL`, `DB_USER`, `DB_PASSWORD` from `.env` with no fallback values.
- **Alternatives:** keep `${DB_PASSWORD:dev_password}` defaults; one big `.env`-only config; a secrets manager.
- **Why:** A default password in source works silently in production if someone forgets the variable. Failing to start is the safe failure. A secrets manager is the right answer later, when there is a real server.

## 2026-12-13 — Spring Security baseline: deny by default, session cookie, cookie-based CSRF

- **Decision:** `anyRequest().authenticated()`, only `/actuator/health` public. Session cookie `HttpOnly`, `Secure`, `SameSite=Lax`. CSRF on, token in an `XSRF-TOKEN` cookie that Angular echoes in `X-XSRF-TOKEN`. Built-in form login and HTTP Basic disabled.
- **Alternatives:** stateless JWT in `Authorization` headers; JWT in `localStorage`; an identity provider such as Keycloak; disabling CSRF because "it's an API".
- **Why:** Cookies marked `HttpOnly` cannot be stolen by injected JavaScript, which is the main weakness of tokens in `localStorage`. Sessions can be revoked instantly. A cookie is sent automatically by the browser, which is exactly why CSRF protection must stay on. JWTs fit better when many separate services must trust one login. Keycloak is a good later project.

## 2026-12-13 — CSRF: Spring Security's built-in `csrf.spa()`

- **Decision:** `csrf.spa()` with a `CookieCsrfTokenRepository` (cookie readable by JavaScript, `SameSite=Strict`).
- **Alternatives:** a hand-written filter that forces the token to load (our first version, `CsrfCookieFilter`); the default session-based CSRF token; disabling CSRF; a custom request handler copied from the docs.
- **Why:** Spring Security loads the CSRF token lazily, so by default no cookie is written until something asks for the token. `spa()` is the officially supported setup for Angular-style apps: cookie storage, acceptance of the plain token Angular sends in `X-XSRF-TOKEN`, and loading the token on every request so the cookie always exists. Less custom security code is better security code.
- **Note:** we switched while chasing a failing cookie test. The real cause of that failure turned out to be a test problem (see LEARNING.md, "Tests can contaminate each other"), so the custom filter was probably fine. We keep `spa()` anyway because it is maintained by the framework.

## 2026-12-13 — API Content-Security-Policy `default-src 'none'`

- **Decision:** The API sends `default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'`.
- **Alternatives:** no CSP; a CSP like `default-src 'self'`.
- **Why:** The API returns only JSON, so nothing it sends should ever load scripts, images or frames. The Angular app will get its own, different CSP from wherever it is served.

## 2026-12-13 — CORS: exact allow-list, empty by default, `*` forbidden

- **Decision:** Origins come from `app.cors.allowed-origins`. Base config: empty. Local: `http://localhost:4200`. The app refuses to start if the list contains `*`.
- **Alternatives:** `*`; allowing every origin and relying on CSRF alone; a reverse proxy so browser and API share one origin and CORS is not needed.
- **Why:** With cookies, browsers refuse `*` anyway. A same-origin reverse proxy is the strongest setup and is likely what we will use when deploying.

## 2026-12-13 — A `UserDetailsService` that always says "no such user"

- **Decision:** Register a service that throws `UsernameNotFoundException` until real accounts exist (step 2b).
- **Alternatives:** leave Spring Boot's default; an in-memory test user.
- **Why:** Without any `UserDetailsService`, Spring Boot creates a user `user` with a random password and prints it in the log. A leftover default login is a classic mistake. An in-memory test user could be forgotten and shipped.

## 2026-12-13 — One shared Testcontainers configuration for all tests

- **Decision:** `PostgresTestConfig` with `@Import`.
- **Alternatives:** a container declared in every test class (what step 1 did).
- **Why:** One definition to change when the Postgres version changes, and Spring can reuse the same application context between test classes that share the same settings.

## 2026-12-13 — Argon2id password hashing via Bouncy Castle (`bcprov-jdk18on:1.87`)

- **Decision:** Use Spring Security's `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()` backed by `org.bouncycastle:bcprov-jdk18on:1.87`.
- **Alternatives:** `BCryptPasswordEncoder` (built into Spring Security with no extra dependency); `SCryptPasswordEncoder` (also uses Bouncy Castle); PBKDF2.
- **Why:** Argon2id is OWASP's primary recommendation for password storage because it is memory-hard (resists GPU/ASIC cracking far better than bcrypt). Bcrypt is a good fallback when minimizing dependencies matters most.

## 2026-12-13 — `users` table (`V2__users.sql`) with DB constraints and nullable profile fields

- **Decision:** Store accounts in `users` with `CHECK` constraints on `role` and lowercase non-blank `email`, a functional `UNIQUE INDEX` on `LOWER(email)`, and nullable `full_name` and `phone`.
- **Alternatives:** Postgres `citext` extension for email; separate `user_profiles` table from day one; storing emails in mixed case and relying only on Java checks.
- **Why:** Keeping `full_name` and `phone` nullable lets a user profile page add or remove details later without breaking auth, while the `LOWER(email)` unique index guarantees case-insensitive uniqueness inside Postgres itself (without needing extra extensions). A separate `user_profiles` table becomes useful if profile attributes grow large.

## 2026-12-13 — JSON session login (`POST /api/v1/auth/login`) with session ID rotation

- **Decision:** Authenticate via `AuthenticationManager` in `AuthController` (`POST /api/v1/auth/login`), rotate the session ID with `request.changeSessionId()`, save the `SecurityContext` in the HTTP session (`COFFEE_SESSION`), and expose `GET /api/v1/auth/csrf`, `POST /api/v1/auth/logout`, and `GET /api/v1/auth/me`.
- **Alternatives:** Spring Security's form login (`application/x-www-form-urlencoded`); stateless JWTs in cookies; HTTP Basic.
- **Why:** Keeps all API contracts JSON for Angular while keeping server-side revocable `HttpOnly` session cookies and CSRF protection (including Login CSRF via `/api/v1/auth/csrf`). Rotating the session ID on login prevents session fixation. JWTs fit better when multiple independent backend services must verify tokens without shared session state.

## 2026-12-13 — Bootstrap initial `ADMIN` from environment variables on startup

- **Decision:** `AdminBootstrapRunner` creates one `ADMIN` from `ADMIN_EMAIL` / `ADMIN_PASSWORD` (minimum 12 characters) only if no `ADMIN` exists yet, and fails startup if only one variable is set or the password is too short.
- **Alternatives:** Hardcoding a seed user/hash in a Flyway SQL migration; creating the first admin via a separate CLI tool.
- **Why:** Keeps credentials out of Git and migrations while staying automatic in local Docker Compose. A CLI tool is better once running in production with an ops team.

## 2026-12-14 — SMTP email via `spring-boot-starter-mail` and Mailpit for local dev

- **Decision:** Use `spring-boot-starter-mail` (`JavaMailSender`) in the backend and `axllent/mailpit:v1.35.0` (SMTP `127.0.0.1:1025`, web inbox `127.0.0.1:8025`) in `docker-compose.yml`.
- **Alternatives:** `mailhog/mailhog` (older unmaintained image); vendor-specific HTTP email SDKs (SendGrid, Resend); writing raw SMTP socket code.
- **Why:** Standard SMTP works identically with a local Mailpit container today and any real SMTP provider in production without changing Java code. Mailpit replaces Mailhog with an actively maintained image using the same ports.

## 2026-12-14 — Single-use SHA-256 hashed auth tokens (`V3__auth_tokens_and_session_version.sql`)

- **Decision:** Store email verification (24h TTL) and password reset (30m TTL) tokens in `auth_tokens` as SHA-256 hashes of 32 `SecureRandom` bytes, invalidated upon reuse or re-issuance, and rotate `users.session_version` on password reset.
- **Alternatives:** Storing raw tokens in the database; stateless signed JWTs for email links (cannot be revoked once issued); keeping active sessions alive after a password reset.
- **Why:** Hashing tokens means a database leak cannot be used to verify accounts or reset passwords. Database-backed tokens are strictly single-use and immediately revocable when a new token is requested. Incrementing `session_version` (checked by `SessionValidationFilter`) immediately logs out stolen sessions after a password reset or account disable.
