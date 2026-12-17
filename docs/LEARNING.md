# Learning notes

Concepts we actually met in the repo.

## Flyway

Flyway runs SQL files in order (`V1__description.sql`, `V2__...`). On startup it creates `flyway_schema_history` and applies anything not recorded there. That is how every environment (your laptop, Testcontainers, later a server) gets the same schema.

## `ddl-auto=validate`

Hibernate can create tables from Java entities (`create` / `update`). That fights Flyway: two tools owning the schema. `validate` means: if an entity does not match the migrated tables, the app refuses to start. The error is the feature.

## Limited database user

The official Postgres image’s `POSTGRES_USER` is a superuser. We keep that user for `docker-entrypoint-initdb.d` (extensions need it). The app uses `coffee_app`, which owns the application database but is not a cluster superuser.

## Actuator

Spring Boot Actuator adds ops endpoints. Many of them (`/actuator/env`, `/actuator/beans`) leak internals. We expose **health** only. Health includes a DB ping so “UP” means “process + database”, not just “JVM is running”.

## Testcontainers

Tests start a throwaway Postgres in Docker, run Flyway, then run assertions. Slower than H2, closer to production. Requires Docker.

## Environment variables

`application.yml` reads `${DB_PASSWORD}` so secrets are not in source. `.env.example` documents names with fake values. Copy it to `.env` (gitignored) on your machine.

## Deny by default

`anyRequest().authenticated()` is the last rule in the chain. Rules are checked top to bottom, so every route you forget to mention ends up protected instead of open. Forgetting to protect something is the most common real-world bug (OWASP A01, Broken Access Control), so we make forgetting safe.

## Session cookies and their flags

After login the server remembers you in memory and gives the browser a random id in a cookie. `HttpOnly`: JavaScript cannot read it, so XSS cannot steal it. `Secure`: sent only over HTTPS. `SameSite=Lax`: not sent on cross-site POSTs, a second line of defense against CSRF.

## CSRF

A browser attaches your cookies to every request to a site, even requests started by another website. A malicious page could make your browser POST to the coffee shop API while you are logged in. The defense: a second secret (the CSRF token) that only pages from our own site can read and attach. Angular reads it from the `XSRF-TOKEN` cookie and sends it in the `X-XSRF-TOKEN` header. An attacker's page cannot read our cookie, so it cannot send the header.

## CORS is not security for your server

CORS tells the *browser* which other websites' JavaScript may read your API's answers. It does not stop `curl` or an attacker's server. Authentication, authorization and CSRF do that work. CORS only prevents other sites from using a victim's browser as a tool.

## Security headers

- `Content-Security-Policy`: what the page may load. For a JSON API, nothing.
- `Strict-Transport-Security`: "always use HTTPS for this site". Browsers ignore it over plain HTTP, which is why the test sends a secure request.
- `X-Content-Type-Options: nosniff`: the browser must not guess that data is something executable.
- `X-Frame-Options: DENY` and `frame-ancestors 'none'`: nobody may put our pages in an iframe (clickjacking).
- `Referrer-Policy: no-referrer`: do not leak our URLs to other sites.

## Testing a protection by trying to break it

`loggedInPostWithoutCsrfTokenIsRejected` is not "does it work", it is "does the attack fail". Security tests should read like attacks.

## Prefer the framework's built-in security setting over your own code

Security code you write yourself needs its own tests and maintenance, and a subtle mistake looks exactly like working code. When the framework has an official setting for your situation (here `csrf.spa()`), use it, and read the current documentation: advice for Spring Security 6 can be outdated for 7.

## Lazy loading can hide a missing cookie

Spring creates the CSRF token only when something needs it, which is normally on the first POST. Angular needs the cookie before that, on the first GET. That is why "does the cookie exist after a GET?" is its own test.

## Tests can contaminate each other

Spring reuses one running application between test classes that have the same configuration. Spring Security's `csrf()` test helper reaches into that shared app and swaps its CSRF token store for a session-based one, and nothing swaps it back. Any later test that expects the CSRF cookie then fails, but only when it runs after the helper. We lost time because the symptom (a missing cookie) pointed at the app while the cause was the test.

How to spot it: a test passes alone but fails in the full run, or the failing test changes when the order changes. Rules we follow: write tests as a real client would behave (get the cookie, send it back), avoid helpers that modify shared application objects, and when a test passes alone but fails in the suite, suspect shared state first.

## Argon2id vs bcrypt

Passwords must never be stored in plaintext or fast hashes like SHA-256 (an attacker with a GPU can test billions of SHA-256 hashes per second). Argon2id is deliberately slow *and* requires RAM for every guess, making GPU/ASIC cracking much more expensive than bcrypt. The stored string starts with `$argon2id$` and includes the salt and parameters, so Spring Security knows how to verify it even if you increase parameters later.

## Session fixation and `changeSessionId()`

If an attacker tricks a user into using a known session ID before logging in, and the server keeps that same session ID after login, the attacker's cookie becomes an authenticated session. Calling `request.changeSessionId()` right after authentication gives the browser a brand-new random session ID while invalidating the old one.

## Account enumeration and generic login errors

If `/api/v1/auth/login` says "unknown email" vs "wrong password" vs "please verify your email first", anyone can probe which email addresses have accounts on your site. Returning the exact same `401 {"error":"invalid_credentials"}` in all three cases denies that information.

## Login CSRF

Why keep CSRF protection on `/api/v1/auth/login`? If login has no CSRF check, a malicious site can silently submit a login form to your API using *the attacker's* credentials, leaving the victim logged into the attacker's account (so the victim's actions or saved payment details land in the attacker's account). Calling `GET /api/v1/auth/csrf` before logging in ensures Angular gets the `XSRF-TOKEN` cookie first.

## Rejecting unknown JSON fields (Jackson 3)

In Spring Boot 4 (Jackson 3), `FAIL_ON_UNKNOWN_PROPERTIES` defaults to `false`, so extra JSON keys like `"role": "ADMIN"` are silently ignored unless you turn `spring.jackson.deserialization.fail-on-unknown-properties: true` on in `application.yml`. Turning it on rejects unexpected fields with `400 Bad Request` across every endpoint.

## Why Flyway migrations are never edited after merging

Once `V2__users.sql` has been applied, Flyway records a checksum of that file in `flyway_schema_history`. If you edit `V2__users.sql` later, Flyway refuses to start because the database and migration file no longer match. Schema changes always go in a new migration (`V3__...sql`).

## Hashing email tokens with SHA-256

Email verification and password reset tokens are secrets just like passwords: if an attacker reads a database backup, raw tokens in `auth_tokens` would let them take over any account. Because our tokens come from 32 cryptographically random bytes (`SecureRandom`), brute-forcing them is infeasible, so a fast cryptographic hash (`SHA-256`) stored in Postgres is enough to keep the database safe without slowing down lookups.

## Why `verify-email` is a `POST`, not a `GET`

Corporate email scanners and browser pre-fetchers often follow `GET` links inside emails automatically before the user clicks them. Making the verification link open an Angular page that submits a `POST` request (with CSRF protection) stops link scanners from consuming a single-use token by accident.

## Why auth emails should not expose dev hints or separate raw tokens

Sending a separate `"If you are testing with Postman, use this token: ..."` block in emails leaks internal tooling details into user-facing messages and encourages users to copy-paste raw secrets manually (increasing phishing/misuse risk). Keeping only the link (`http://.../verify-email?token=...`) still delivers the secret inside the URL query string, so the Angular app hosting those pages must also send `Referrer-Policy: no-referrer` so the token never leaks in a `Referer` header. During local API-only testing before the frontend exists, you can still copy the token value directly after `?token=` in Mailpit (`http://127.0.0.1:8025`) because our `Base64.getUrlEncoder().withoutPadding()` tokens only contain URL-safe characters (`A-Z`, `a-z`, `0-9`, `-`, `_`).

## Timing side-channels on registration (dummy hashing)

Argon2id is intentionally slow (often tens of milliseconds). If `POST /api/v1/auth/register` returned immediately when an email already existed and only ran `passwordEncoder.encode(...)` for new emails, an attacker could time responses to tell which email addresses are already registered—even though the HTTP status (`202 Accepted`) and JSON message are identical. Running a dummy `passwordEncoder.encode(request.password())` on the duplicate-email path makes both branches take similar time.

## Defense in depth: URL rules + `@PreAuthorize` on services

`SecurityConfig` checks `/api/v1/admin/**` at the HTTP filter level, and `@PreAuthorize("hasRole('ADMIN')")` on `AdminUserService` checks the caller's role again at the Java method boundary. If a future developer adds a new controller route under a different URL path (or forgets a matcher in `SecurityConfig`) and calls `AdminUserService`, Spring Security still throws `AccessDeniedException` before any business logic runs.

## Why `PagedResponse` enforces a max page size and fixed sort

Returning an unbounded list (`findAll()`) lets any caller trigger huge memory allocation and slow database queries (DoS). Capping `size` at `50` and sorting by a fixed allow-listed column (`id`) avoids both resource exhaustion and SQL/JPQL property-injection bugs from user-supplied `sort=` strings.

## `BigDecimal` scale (`NUMERIC(12,3)`) vs `RoundingMode.UNNECESSARY`

When accepting TND millimes (`3` decimal places), `@Digits(integer = 9, fraction = 3)` stops requests like `1.2345` at validation time, and `price.setScale(3, RoundingMode.UNNECESSARY)` in `MenuItem` acts as a second safety net in Java: `3.25` safely becomes `3.250`, while anything with 4+ decimal places throws instead of silently rounding money.

## Public vs admin DTO projection (avoiding unnecessary data exposure)

Anonymous visitors see `PublicMenuItemResponse` (`inStock: true/false`, no `stockQuantity`, no timestamps, and no `available = false` items), while admins see `AdminMenuItemResponse` with exact `stockQuantity`, `available`, and timestamps. Returning separate DTOs prevents leaking internal inventory levels or unpublished items.

## Atomic stock decrement & deadlock prevention

If two staff members order the last espresso at the exact same millisecond, reading `stockQuantity` in Java and saving `stockQuantity - 1` would let both succeed and drop stock to `-1` (a race condition / TOCTOU bug). Using a single SQL `UPDATE menu_items SET stock_quantity = stock_quantity - :qty WHERE id = :id AND available = true AND stock_quantity >= :qty` lets Postgres lock the row atomically and return `0` updated rows to the second request, rolling back its entire transaction. Sorting `menuItemId`s in ascending order before updating prevents deadlocks when two orders share multiple items in reverse order.

## Snapshotting prices in `order_items`

If `order_items` only pointed to `menu_items.price_tnd`, changing the price of Espresso next month would rewrite every past receipt and sales report. Copying `item_name` and `unit_price_tnd` into `order_items` at order creation keeps historical totals accurate.

## Preventing IDOR with `findByIdAndCustomerId`

Never look up a customer-owned resource by `findById(id)` alone and forget to check ownership. Loading `findByIdAndCustomerId(id, currentUserId)` ensures Customer B gets `404` for both Customer A's order and walk-in guest orders (`customer_id IS NULL`), without leaking whether an order ID exists.

## Dynamic tables and database overlap constraints

The `tables` table stores a seat count and an `active` flag. Admin deletion is a soft delete: the table becomes inactive, but existing reservation assignments remain available in history. Admin seat updates may require a new table assignment; the service searches for a suitable available table and rolls the whole change back if no replacement exists.

The reservation overlap constraint uses PostgreSQL `btree_gist`. It compares a table ID with a time range built from `reservation_date`, `start_time`, and `end_time`. The constraint rejects overlapping assignments at the database layer, so an application race cannot create double bookings. The application also checks availability before insertion to return a clear `409 Conflict`, while the database remains the final authority.
