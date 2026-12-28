# Firefighters

A browser game with a React + TypeScript frontend and a Java 21 + Spring Boot backend. The public introduction includes Login and Sign up screens, persistent account authentication, and a public game-preview area. Gameplay will be added once the rules are defined.

## Local development

Prerequisites: Java 21, Maven 3.9+, Node.js 22.12+ and npm.

Start the backend:

```sh
cd server
mvn spring-boot:run
```

In a second terminal, start the frontend:

```sh
cd client
npm ci
npm run dev
```

Open http://localhost:5173. Vite proxies `/api`, `/auth`, `/users`, `/public`, and `/games` to the backend on port 8080. The introduction is public. Login controls appear only after the backend confirms that the browser is unauthenticated. The public game-preview list currently returns no games and displays a coming-soon message.

## Containers

With Docker Engine and Docker Compose v2 installed, run from this directory:

```sh
docker compose up --build
```

Open http://localhost:8080. Set `APP_PORT` to change the published frontend port. Nginx serves the compiled frontend and proxies `/api`, `/auth`, `/users`, `/public`, and `/games` to Spring Boot over the internal Compose network. Both runtime images run as non-root users. The backend is not published to the host.

```sh
docker compose down
```

## API documentation

The backend generates an OpenAPI description from its controllers using springdoc-openapi. Swagger UI lets you inspect requests and responses and try endpoints interactively.

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- OpenAPI YAML: http://localhost:8080/v3/api-docs.yaml

These paths also work through Vite on port 5173 and through the frontend container on the configured `APP_PORT`. The specification describes application endpoints under `/api/**`, `/auth/**`, `/users/**`, `/public/**`, `/games`, and `/games/**`; Actuator health endpoints are operational probes and are excluded. New API controllers are discovered automatically; use OpenAPI annotations for descriptions and examples.

A fresh YAML specification is generated automatically during the backend build:

```sh
cd server
mvn clean verify
```

The output is `server/target/openapi/firefighters-api.yaml` (relative to the repository root). `mvn package` also generates it. The integration tests start a temporary backend on a free port, validate that the YAML matches the JSON specification, then save the file. No separately running server is required, and your development server can stay running. Generation failures fail the build. Skipping tests also skips this export.

The generated file is a build artifact excluded from Git. `server/src/main/openapi/firefighters-api.yaml` is the committed source-tree snapshot; to refresh that snapshot after a successful build, run from the repository root:

```sh
cp server/target/openapi/firefighters-api.yaml server/src/main/openapi/firefighters-api.yaml
```

The [game API guide](server/docs/features/setup/API.md) documents creation, current-game redirects, full configuration, offset listing, authentication, and actionable error responses. Setup editing and lifecycle mutations remain planned.

### TypeScript API types

The client uses `openapi-typescript` to generate
`client/src/generated/firefighters-api.d.ts` from the checked-in
`server/src/main/openapi/firefighters-api.yaml`. Generation runs automatically
before `npm run dev` and `npm run build`; no running backend is needed. The
frontend Docker build uses the same schema and generation command.
The generator is pinned to 6.7.6, which supports OpenAPI 3.1 without depending on
the TypeScript 5 compiler API; the application keeps using TypeScript 7.

To regenerate manually after refreshing the YAML snapshot:

```sh
cd client
npm run generate:api
```

Commit the refreshed YAML and generated declaration together. To check for stale
declarations without changing the file, run `npm run check:api` in `client`.
Import generated types with, for example:

```ts
import type { components } from '../generated/firefighters-api';

type RegistrationStatus = components['schemas']['RegistrationStatus'];
```

These declarations describe the schema; they do not validate responses at runtime.

## Verification

```sh
cd server
mvn verify
```

```sh
cd client
npm run build
```

The backend integration tests start a real HTTP server and verify application info, health, the generated OpenAPI schema, Swagger UI and its configuration. The frontend build includes TypeScript checking.

Maven loads Mockito's instrumentation agent when the test JVM starts, so mocking does not need JVM self-attachment. The dependency plugin resolves the test-scoped Mockito JAR, and Surefire preserves additional JVM arguments supplied through `argLine`. To verify with JVM attachment disabled, run `mvn --batch-mode -DargLine=-XX:+DisableAttachMechanism test` from `server/`. The full suite still requires permission to open local HTTP and SMTP server sockets; preloading Mockito does not remove that requirement.

## Structure

- `client/`: React application, Vite development proxy, Nginx runtime.
- `server/`: Spring Boot REST API, health probes and executable JAR.
- `compose.yaml`: builds and connects both containers.

The backend exposes `GET /public/info` and `GET /actuator/health` (including readiness and liveness probes). `PORT` changes its listening port for standalone deployment; Compose and proxy configuration assume the default 8080.

## Accounts and persistent login

Create an account through **Sign up**, using a case-insensitive username (3–40 letters, numbers or underscores), a valid email address, and a password of at least 12 characters, at most 72 UTF-8 bytes. Email syntax is checked in the browser and server; ownership is checked by confirmation. Usernames and normalized email addresses must be unique. Passwords are BCrypt hashes; authentication credentials are not stored in browser local storage.

Registration atomically saves a 10-character confirmation code and an email job, then opens the confirmation screen. A background worker delivers the email after commit; the request never waits for SMTP. The default code lifetime is 15 minutes. Until confirmation, the password grants only a restricted session: game APIs remain inaccessible and no remembered-login token is issued. Logging in later, or reloading with an active restricted session, returns to confirmation. Entering a valid code completes registration and signs in persistently without asking for the password again.

The confirmation screen displays the destination address and a resend countdown. The server enforces the delay (60 seconds by default), including concurrent requests, and returns HTTP 429 with `Retry-After` when requested early. A resend issues an additional code with its own expiry and resets the shared incorrect-attempt count. All earlier unexpired codes for that account remain valid; resending does not extend their lifetimes. After five incorrect attempts by default, request a new code. Confirmation records store hashes; the codes are never returned by the API, expire, and can be used once. SMTP failure leaves the account pending and retries the same queued code automatically. A resend preserves earlier queued jobs, even while SMTP is unavailable. Successful confirmation with any valid code invalidates every code for that account and clears all its queued jobs.

Email confirmation is required for new registrations. The initial schema defaults new accounts to unconfirmed.

### Password lockout and recovery

The account stores `password_attempts` and nullable `password_lockout_until`. Password failures are consecutive: a successful password login clears both fields. At the configured threshold, new password and remembered-cookie logins are blocked until the lockout expires. Attempts during lockout do not increment the counter or extend it. After expiry, the next password attempt starts a fresh counting period. Existing authenticated sessions remain active during password lockout. All rejected password logins return HTTP 401 with JSON `message`, `remainingAttempts` and `lockoutUntil`. The remaining count is measured after the failed submission; at lockout it is zero and the timestamp gives the UTC unlock time. Unknown accounts receive null counts/timestamps. The client shows remaining attempts and formats the unlock time locally. These account-specific counters can disclose whether an account exists; this is the tradeoff of exposing them before authentication.

Recovery is available during lockout. A recovery request always returns HTTP 202 and performs code-generation/hash work even for unknown accounts. New recovery messages go only to `email` when verified, never to `proposed_email`. Recovery has its own cooldown, lifetime and incorrect-code budget. Resends preserve earlier unexpired tokens for the same purpose and address. Invalid recovery-code attempts do not count as incorrect passwords.

A successful reset atomically changes the password, clears password lockout and recovery attempts, deletes every recovery token and pending recovery email, and revokes remembered logins. Incrementing `credentials_version` invalidates existing authenticated sessions on their next request, across server instances. Login with the new password is required; reset does not sign in automatically. Cookie issuance/restoration coordinates with reset through the account row lock to prevent an in-flight login from restoring access with old credentials.

`proposed_email` holds the address awaiting verification while `email` retains the current address. Tokens are bound to `target_email`, so a token for one address cannot validate another. These fields prepare future email-change functionality; self-service email changes are exposed through the user profile and pending email-change resource. Initial signup stores the submitted address with `email_verified=false` and mirrors it in `proposed_email`; confirmation marks it verified and clears the proposal. Recovery is never available to an unverified initial address.

| Variable | Default | Purpose |
| --- | --- | --- |
| `PASSWORD_MAX_ATTEMPTS` | `5` | Consecutive incorrect passwords before temporary lockout |
| `PASSWORD_LOCKOUT_DURATION` | `15m` | Duration of password lockout |
| `PASSWORD_RECOVERY_RESEND_DELAY` | `60s` | Minimum time between recovery emails |
| `PASSWORD_RECOVERY_TOKEN_LIFETIME` | `15m` | Individual recovery-code lifetime |
| `PASSWORD_RECOVERY_MAX_ATTEMPTS` | `5` | Shared incorrect recovery-code attempts before a resend is required |

Both recovery endpoints require the existing CSRF cookie/header pair: first `GET /auth/me`, then copy `XSRF-TOKEN` into the `X-XSRF-TOKEN` request header. The existing React development proxy already forwards `/auth/**` to the backend. Recovery uses the same sender (`REGISTRATION_EMAIL_FROM`) and delivery scheduler (`REGISTRATION_DELIVERY_*`) as confirmation emails. The recovery API is available for frontend integration; recovery screens have not yet been added.


Spring Security uses an HttpOnly, SameSite=Lax persistent login cookie backed by database tokens. It restores authentication after browser or backend restarts. The remembered login expires after 30 days by default; restoration renews that window. The ordinary server session has a 30-minute idle timeout. Sign out clears browser cookies and revokes the account's remembered-login tokens (other existing sessions can remain active until their session expires).

Accounts and remembered tokens are stored in a file-backed H2 database at `server/data/firefighters` during local development. Compose stores `/app/data` in the `firefighters-data` named volume, surviving container replacement and normal `docker compose down`. Removing that volume deletes accounts. Tests use an isolated in-memory database.

Configuration:

| Variable | Default | Purpose |
| --- | --- | --- |
| `LOGIN_LIFETIME_SECONDS` | `2592000` | Remembered-login lifetime in seconds |
| `SECURE_COOKIES` | `false` | Set to `true` for HTTPS deployments; applies to session and remembered-login cookies |
| `DATABASE_URL` | `jdbc:h2:file:./data/firefighters` | JDBC URL |
| `DATABASE_USER` | `sa` | Database user |
| `DATABASE_PASSWORD` | empty | Database password |
| `FLYWAY_ENABLED` | `true` | Apply versioned migrations at startup for local development; set false when deployment jobs own migrations |

H2 is the self-contained development database. The PostgreSQL JDBC driver and Flyway PostgreSQL module are also included; select PostgreSQL by setting `DATABASE_URL=jdbc:postgresql://localhost:5432/firefighters`, `DATABASE_USER`, and `DATABASE_PASSWORD`. H2 remains the default. Integration tests use H2 by default; the focused game-persistence tests have also passed against PostgreSQL 12. PostgreSQL coverage for other features remains unverified. A cloud deployment with multiple application instances needs a suitable shared database per deployment, plus an explicit session affinity/shared-session strategy. Keep the migration job and server on the same release's migrations. This change does not add a cloud migration runner. Before public deployment, configure HTTPS/secure cookies, database credentials and login/signup rate limits at the gateway or application layer.

Spring Security issues a JavaScript-readable, host-only `XSRF-TOKEN` cookie (`Path=/`, `SameSite=Lax`, and `Secure` when `SECURE_COOKIES=true`). The initial `GET /auth/me` request establishes it before account controls appear. The shared browser API client (`client/src/api/http.ts`) reads the current cookie and copies it into `X-XSRF-TOKEN` on every mutation. No token lookup, in-memory cache, or request coordination is needed. Login and logout issue fresh CSRF cookies; authentication cookies remain HttpOnly. A cookie alone is insufficient: the matching header is required. Failed mutations are never automatically replayed. If the cookie is missing, the client asks the user to reload instead of sending an unprotected mutation. CSRF protection applies to registration, login and logout. All `/api/**` endpoints require the `PLAYER` role by default. `/auth/signup`, login/logout, session status and `/public/**` are public; `/auth/me/verify` requires authentication. User profiles are readable by their owner, including a restricted pending-registration session; updates and email-change cancellation require a confirmed player. Confirmation listing and issuance currently require any authenticated session; finer owner/admin authorization is deferred. Recovery endpoints remain available without a session and require CSRF protection. In-game assets outside `/assets/**` are denied unless explicitly authorized; `/assets/**` is reserved for public frontend build resources.

| Endpoint | Behavior |
| --- | --- |
| `POST /auth/signup` | JSON `{ "username": "...", "password": "...", "email": "..." }`; creates a pending user/profile and initial confirmation atomically. Returns 201 with `Location: /users/{userid}` without waiting for SMTP. Log in to establish a restricted session. |
| `POST /auth/login` | URL-encoded `username` and `password`; returns 204 or 401. Follow with `/auth/me` to distinguish full authentication from a pending registration. |
| `POST /auth/logout` | Clears authentication; returns 204. |
| `GET /auth/me` | Session state (`ANONYMOUS`, `REGISTRATION_PENDING`, or `AUTHENTICATED`), plus `username` and `userId` when signed in; initializes the CSRF cookie. User IDs are normalized usernames. |
| `POST /auth/me/verify` | JSON `{ "token": "..." }`; verifies any eligible code for the caller's pending address, for either initial registration or an email change. Initial verification establishes full authentication and persistent cookies. Returns 303 with `Location: /web/profile`. Fetch follows this redirect without navigating the page; React refreshes state and handles navigation. |
| `GET /users/{userid}` | Owner's profile, email verification state, proposed email and `links`. No password material. |
| `POST /users/{userid}` | Update title, email or password. A new email creates a pending change and queues its initial code, retaining the current verified email. Password changes require current-password verification and matching new passwords. Returns 200 with the updated profile. |
| `GET /users/{userid}/confirmations` | Array of unexpired confirmation metadata for the pending email, newest first; no codes or hashes. Returns an empty array when none remain. |
| `POST /users/{userid}/confirmations` | Issues another code and queues its email. Returns 201 with email/expiry/resend timing, or 429 with timing and `Retry-After`. Earlier unexpired codes remain valid. |
| `GET /users/{userid}/email-change` | Pending email change with `email` and latest `confirmation` metadata (nullable after cleanup); returns 404 when no change is pending. |
| `DELETE /users/{userid}/email-change` | Cancels the proposal and invalidates its codes and queued emails, preserving the verified address. Returns 204 even when no change exists. |
| `POST /users/{userid}/password-recovery` | No body required. Always returns 202, including unknown/unverified users and cooldowns. Queues a recovery code only for the current verified email. The user enters their ID into the recovery form. |
| `POST /users/{userid}/password-recovery/reset` | JSON `{ "token": "...", "password": "..." }`; returns 204 after resetting, or 400 for invalid/expired codes or password-policy violations. Requires a subsequent login. |
| `GET /public/info` | Public application information. |
| `GET /public/games/preview` | Public teaser list with `id`, `title`, `description`; currently empty. |

Profile responses include `links.self` and `links.confirmations`. They include `links.emailChange` only while an email change is pending; clients can GET or DELETE that URL. The former `/signup/**`, `/api/profile/**` and `/auth/password-recovery/**` endpoints are removed.

The teaser endpoint deliberately exposes only public fields. The introduction can render returned entries without requiring a login; joining games will use protected endpoints when implemented. Swagger UI and Actuator health remain available for development and operational checks.

## Registration email / SMTP

Configure outgoing mail in `server/src/main/resources/application.yaml` (`spring.mail.*`), through environment variables, or via normal external Spring Boot configuration. Compose forwards the variables below. SMTP settings must refer to a server reachable **from the backend container** when using Compose.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SMTP_HOST` | `localhost` | Outgoing SMTP server |
| `SMTP_PORT` | `25` | SMTP port |
| `SMTP_USERNAME` | empty | SMTP login |
| `SMTP_PASSWORD` | empty | SMTP password |
| `SMTP_AUTH` | `false` | Enable SMTP authentication |
| `SMTP_STARTTLS` | `false` | Enable and require STARTTLS |
| `REGISTRATION_EMAIL_FROM` | `no-reply@firefighters.local` | Sender address; use an address accepted by your SMTP service |
| `REGISTRATION_RESEND_DELAY` | `60s` | Minimum time between emails for a pending account |
| `REGISTRATION_TOKEN_LIFETIME` | `15m` | Confirmation-code lifetime |
| `REGISTRATION_MAX_ATTEMPTS` | `5` | Maximum incorrect attempts per issued code |

For authenticated submission, typically configure `SMTP_PORT=587`, `SMTP_AUTH=true`, and `SMTP_STARTTLS=true`, with credentials supplied by your mail provider. No credentials or real SMTP service are bundled. For local development, point `SMTP_HOST` and `SMTP_PORT` at a local mail catcher; its inbox shows the confirmation code. SMTP connection, read and write timeouts are each 5 seconds.

The form acknowledges queued delivery; SMTP failures are logged and retried by the worker without rolling back registration. The aggregate Actuator health endpoint includes mail health; Compose uses `/actuator/health/readiness` so SMTP availability does not prevent public pages and existing-account login from working. Tests use mocked mail for account flows and an isolated local SMTP server to verify actual email transport. No tests send email externally.

## Persistence

The server uses Spring Data JDBC (`spring-boot-starter-data-jdbc`), without JPA or Hibernate. Mapped records and their repositories live under `server/src/main/java/com/firefighters/dao`, grouped into `auth` and `signup`:

- `Account` / `AccountRepository` map accounts. The database supplies `created_at`; the mapping treats it as read-only.
- `AccountToken` / `AccountTokenRepository` map purpose-specific email-verification and password-reset tokens, with their target address, issuance time, individual expiry and resend availability. There is no separate `EmailConfirmation` record. Token-entry attempt budgets live on the account and remain independent of password failures.
- `RegistrationEmail` / `RegistrationEmailRepository` map the delivery outbox.
- `PersistentLogin` / `PersistentLoginRepository` map remembered-login series. `RepositoryPersistentTokenStore` adapts these repositories to Spring Security's `PersistentTokenRepository` interface.

Services use repository operations and explicitly save changed records. References between aggregates remain scalar IDs; saving an account does not implicitly replace its confirmation or login records. Services use mapped objects and repositories rather than `JdbcTemplate`. Most queries are derived from repository methods. The outbox repository also extends `PagingAndSortingRepository`; a small repository fragment implements `findReadyForDelivery(now, pageable)` with mapped `Criteria` and `JdbcAggregateOperations`. The worker supplies `PageRequest.of(0, 10, Sort.by("availableAt").ascending())`, so batch size and ordering are not embedded in SQL or the method name. It returns a `List` without an unnecessary total-count query. Handwritten SQL remains only in Flyway migrations and schema-test fixtures that verify database defaults and repository compatibility.

Flyway remains the schema authority. `V1__initial_schema.sql` creates the initial schema, including the outbox and non-null `version` columns defaulting to zero. `V2__multiple_confirmation_codes.sql` moves existing pending code hashes into a separate table and permits multiple outbox jobs per account, preserving existing expiry, attempt counts, and queued delivery state. `V3` removes the code version column; `V4__account_security_and_tokens.sql` adds the account security fields, migrates codes and timing into `account_tokens`, and removes the former confirmation tables. Mutable mapped objects have a null `@Version`, which lets `save()` insert an assigned username or series ID; loaded objects retain their version and use updates with optimistic locking. Always use the object returned by `save()`, which carries the new version. Immutable account tokens have no version column and are created with an explicit `JdbcAggregateOperations.insert()`.

Flyway applies V2–V4 automatically on startup to databases using the current V1 migration, preserving pending codes, expiry, resend timing, incorrect-code counts and queued emails; no database reset is required for this change. Preserve applied migrations and add new versioned migrations for subsequent changes. The default local H2 files are under `server/data/`, and Compose stores its database in the `firefighters-data` volume.

The existing service transaction boundaries remain in place. Password authentication, confirmation, resend, recovery and remembered-login issuance/restoration lock the account through `findForUpdateByUsername()`, a derived query annotated with Spring Data JDBC's `@Lock(PESSIMISTIC_WRITE)` before reading or modifying its codes. Wrong-code attempts still commit through the deliberate `noRollbackFor = AccountException.class` setting; registration and its email job commit or roll back together, without contacting SMTP. Ordinary account lookups remain unlocked. Remembered-token rotations additionally lock their series within a transaction, and revocation deletes the requested user's series through a repository-derived delete.

`PersistenceConfiguration` uses unquoted identifiers to match the existing Flyway tables across database dialects. Integration tests cover fresh schema creation, database defaults, assigned-ID inserts, creation-time preservation, stale-write rejection, remembered-token behavior, and the original registration/transaction/concurrency flows.

## Confirmation email outbox

The delivery table is `email_confirmations_outbox`, mapped through Spring Data JDBC and shared by confirmation and password-recovery messages. Each job records its token purpose; workers check the purpose and the account's current target address before sending. The initial Flyway migration creates it and its due-job index directly. Registration/resend saves the confirmation hash and delivery job in one short database transaction. Successful confirmation clears any pending job. No network calls take place in these transactions.

The background worker claims up to ten due jobs per pass, using an expiring lease. Claiming and completion/retry each use separate short transactions. SMTP runs between them with no active transaction, transaction synchronization, database connection, or row lock retained by the worker. Calling the worker from a transactional scope is rejected. Multiple application instances can share the queue; an expired lease allows another worker to recover after a crash. Only the current lease owner can complete or reschedule a job. Jobs whose code has expired or been revoked are discarded. Resending does not revoke earlier codes or their queued jobs.

| Variable | Default | Purpose |
| --- | --- | --- |
| `REGISTRATION_DELIVERY_ENABLED` | `true` | Run the background delivery schedule |
| `REGISTRATION_DELIVERY_POLL_INTERVAL` | `1s` | Delay between delivery passes |
| `REGISTRATION_DELIVERY_RETRY_DELAY` | `30s` | Retry delay after SMTP failure |
| `REGISTRATION_DELIVERY_LEASE_DURATION` | `2m` | Claim lease; configure longer than expected SMTP delivery time |

A pending job temporarily contains the sendable confirmation code, destination, hash and expiry. It is removed after SMTP acceptance, confirmation, or expiry cleanup; confirmation records retain only the hash. Treat this outbox like a mail queue when controlling database/backup access. Retrying preserves the code and original expiry; email text shows that absolute expiry rather than claiming a fresh lifetime at delivery.

Delivery is at least once: a crash after SMTP accepts a message but before completion is recorded can result in a duplicate email with the same code. SMTP cannot provide an atomic transaction with the database, and delivery order of messages already in flight cannot be guaranteed. Tests cover rollback without delivery, retry/backoff, lease recovery, stale-worker acknowledgements, multiple workers, scheduled delivery, and releasing the account lock and JDBC connection while SMTP is blocked.

## Game setup defaults

Game setup defaults are configured in `server/src/main/resources/game-defaults.yaml`, imported by `application.yaml`, under `firefighters.setup.modes` and `firefighters.setup.difficulties`. Spring also loads `game-defaults-{profile}.yaml` for active profiles; those variants override the imported base values. Normal external-configuration overrides still apply. For example, `firefighters.setup.difficulties.hero.options.setup.explosions=5` changes the Hero preset, while `firefighters.setup.modes.regular.options.gameplay.cannon=false` changes the Regular-mode baseline. Both modes apply difficulty presets. Family mode defaults to `FAMILY`, Regular mode to `BASIC`; Regular mode may also use `FAMILY` preparation counts without changing its gameplay rules. Missing mode/difficulty definitions or invalid hot-spot contribution metadata fail startup.

Backend callers use `SetupDefaults.mode(GameMode)` and `SetupDefaults.difficulty(Difficulty)` to obtain typed defaults, rather than navigating maps. The definitions return mutable option copies suitable for merging user overrides. Specialist abilities and mode strategies remain code-defined; available role selection and rule option defaults are configurable. Numeric specialist definitions live in the same file under `firefighters.gameplay.specialists`. `SpecialistCatalog.get(id)` provides one immutable metadata record, and `all()` lists every configured specialist in stable ID order. Names/descriptions are client translations keyed by ID; bonus-AP interpretation and special actions remain in specialist code. Numeric metadata is deployment configuration, not a per-game user override.

## Backend package layout

- `com.firefighters.account`: the public `AccountManagement` facade, `RegistrationStatus`, application-level `AccountException`, and shared username normalization.
- `com.firefighters.account.impl`: the package-private `DefaultAccountManagement` implementation, including registration, confirmation, recovery, validation and private token helpers; recovery configuration also lives here.
- `com.firefighters.auth`: the `SessionAuthentication` HTTP session-establishment interface.
- `com.firefighters.auth.spring`: Spring Security integration: `AccountUserDetailsService`, authentication provider, principal and login failure exception, filters/handlers, remembered-login transactions, persistent-token-store adapter, session implementation and security configuration.
- `com.firefighters.signup`: registration configuration and confirmation/recovery email rendering.
- `com.firefighters.signup.mail`: outbox claiming, delivery worker and scheduling configuration.
- `com.firefighters.dao`: shared JDBC mapping configuration.
- `com.firefighters.dao.auth`: account, account-token and persistent-login records and repositories.
- `com.firefighters.dao.signup`: outbox records, repositories and the `RegistrationEmailQueries` fragment interface.
- `com.firefighters.dao.signup.impl`: the fragment implementation; Spring Data discovers it in this subpackage by its `Impl` suffix.
- `com.firefighters.api`: HTTP controllers and shared response models. `AuthController` exposes session status and current-user verification under `/auth`; `SignupController` creates users through `/auth/signup`. `ProfileController` exposes `/users/{userid}` and pending email changes, and `ConfirmationController` lists and issues confirmations under that user. Login/logout remain handled by Spring Security filters.

Controllers inject `AccountManagement` for account operations; they never depend on its implementation, security adapters or repositories. `SignupController` separately injects `SessionAuthentication` to establish the session after confirmation, keeping cookies, session rotation and security-context handling out of the account facade and controller. The former `AccountService`, `RegistrationService`, `PasswordRecoveryService` and `AccountTokenService` have been replaced by this boundary. Spring's `UserDetailsService` implementation only loads security principals and performs no account-management operations.

Each public facade operation owns its transaction. Token generation, issuance, verification and revocation are private helpers in that same transaction. The facade uses application results and exception reasons, with no servlet or Spring Security types in its contract; controllers translate `AccountException` into the existing HTTP status, error body and `Retry-After` header. The URL redesign changes HTTP endpoints and response representations without requiring a database migration.

Configuration properties are discovered by `@ConfigurationPropertiesScan` on `FirefightersApplication`, including the account implementation, security integration, signup and delivery packages.

## Web resources

All page routes live under `/web/`: `/web/`, `/web/auth/login`, `/web/auth/signup`,
`/web/auth/confirm`, and `/web/profile`. The router uses Vite's `/web/` base, so links,
redirects, browser history, and direct page loads consistently use that prefix.
The site root redirects to `/web/`.

Frontend routes require a fully authenticated account by default. Only the index
and `/auth/*` (relative to `/web/`) are unprotected. Auth pages default to anonymous
access; only pending-account pages (currently confirmation) are listed explicitly.
Unknown auth pages show Not Found for anonymous users and follow the same redirects
as login/signup for other account states. Authenticated users are
sent to their remembered protected destination or the index. Unknown protected
paths require authentication before showing Not Found. The former `/web/login`,
`/web/signup`, and `/web/confirm` routes have no aliases.

REST endpoints use separate root paths: `/auth/**`, `/users/**`, `/api/**`, and
`/public/**`. For example, `/web/auth/signup` is the page while `POST /auth/signup`
is the registration API.

Static resources use reserved subdirectories that do not fall back to page HTML:

| Resource | Source | URL | Access |
| --- | --- | --- | --- |
| Built client JavaScript, CSS, and imported public assets | `client/src/`, built into `client/dist/web/assets/` | `/web/assets/...` | Public |
| Public images and other static media | `server/src/main/resources/web/resources/` | `/web/resources/...` | Public |
| Detailed game graphics and other protected media | `server/src/main/resources/web/private/` | `/web/private/...` | Confirmed users (`ROLE_PLAYER`) |

For example, `server/src/main/resources/web/private/maps/station.svg` is requested as
`/web/private/maps/station.svg`. Use this URL directly in an image's `src`; keep private
media out of client imports, since bundling an imported file publishes it as a public asset.
Vite's root-level `public/` copying is disabled. Put shared static media in the backend's
`web/resources/` resource directory instead.

The Vite development proxy forwards REST endpoints and `/web/resources/` and
`/web/private/` to the backend with the current cookies. Other `/web/` requests
are handled by the client development server. In production, Nginx serves the
page entry point from `client/dist/web/index.html` and generated assets from
`client/dist/web/assets/`; it proxies REST paths and the two media namespaces.
`/web/private` and its entire subtree always go through Spring Security and are
never served from the public client build. Anonymous requests receive 401;
accounts awaiting email confirmation receive 403. Successful private responses
use `Cache-Control: no-store`; missing media and generated assets return 404
rather than the application HTML. Unknown root paths no longer load the SPA.
