# Server repository layout

This guide describes the current `server/` source tree and where new backend code belongs. Paths below are relative to `server/` unless stated otherwise. Package names are relative to `com.firefighters`.

Use this guide with [ARCHITECTURE.md](ARCHITECTURE.md) for architectural and HTTP rules, [CODING.md](CODING.md) for implementation requirements, and [AGENTS.md](../AGENTS.md) for development checks. The root [README](../../README.md) covers running the application and deployment configuration. Feature requirements and designs describe intended behavior; the component tables below describe implemented entry points.

## Directory map

| Location | Responsibility and placement rules |
| --- | --- |
| `pom.xml` | Java 21 / Spring Boot Maven build, dependencies, packaging, and test-time OpenAPI export configuration. The dependency plugin resolves the test-scoped Mockito agent JAR; Surefire loads it at test JVM startup to avoid self-attachment and preserves additional `argLine` arguments. |
| `Dockerfile` | Maven build stage and non-root Java runtime image; packaged application is `target/firefighters-server.jar`. Root `../compose.yaml` wires deployment services. |
| `src/main/java/com/firefighters/FirefightersApplication.java` | Application entry point; component and configuration-properties scanning starts at `com.firefighters`. Keep new application features under this root. |
| `src/main/java/com/firefighters/<feature>/` | Feature contracts, data structures, implementations, HTTP adapters, and persistence. See package rules below. |
| `src/main/resources/application.yaml` | Application/infrastructure defaults, environment-variable mappings, and the required import of `game-defaults.yaml`. |
| `src/main/resources/game-defaults.yaml` | Game setup limits, mode defaults, and difficulty presets under `firefighters.setup`, plus specialist numeric metadata under `firefighters.gameplay.specialists`. Imported by `application.yaml`; supports `game-defaults-{profile}.yaml` variants. |
| `src/main/resources/application-local.yaml` | `local` profile overrides: PostgreSQL, local mail defaults, Swagger CSRF support, and optional `./dev-local.yaml` import. |
| `src/main/resources/db/migration/` | Versioned SQL Flyway migrations, currently V1–V5. Preserve applied migrations; add the next version for schema changes. |
| `src/main/resources/db/vendor/{vendor}/` | Database-specific SQL migrations; V7 game persistence and V8 database ownership enforcement have H2 and PostgreSQL variants. Spring Boot expands `{vendor}`; direct Flyway tests select the actual vendor explicitly. |
| `src/main/java/db/migration/` | Java Flyway migrations, currently V6 (account deletion). This package intentionally sits outside the application package for Flyway discovery. |
| `src/main/resources/web/resources/` | Reserved location for public backend media served at `/web/resources/**`; currently only test fixtures populate this namespace. |
| `src/main/resources/web/private/` | Reserved location for protected backend media served at `/web/private/**`; currently only test fixtures populate this namespace. |
| `src/main/openapi/firefighters-api.yaml` | Committed OpenAPI snapshot consumed by client API generation. Refresh from the test export; do not treat it as the primary API definition. |
| `src/test/java/` | Unit and integration tests, normally mirroring production packages. Root-package migration and application tests cover concerns spanning features. |
| `src/test/resources/` | `application-test.yaml` and public/private media fixtures. Tests use in-memory H2 with Flyway; scheduled mail delivery is disabled by default. |
| `docs/` | Shared architecture, coding, repository, gameplay, and backlog documents. |
| `docs/features/<feature>/` | Feature requirements, design decisions, principles, and implementation plans. Keep detailed feature specifications here. |
| `target/` | Generated classes, reports, packaged JAR, and `openapi/firefighters-api.yaml`. Never use build output as source. |
| `data/`, `dev-local.yaml` | Ignored local database state and developer overrides. The default H2 path is relative to the process working directory (`server/data/` when launched from `server/`). Keep credentials and runtime data out of source control. |

The React application belongs in `../client/`. Its pages and built assets are served by Vite/Nginx under `/web/`; backend media mappings are separate. Do not copy frontend build output into backend source resources or place protected media in the public client bundle. IDE state, JVM attach files, and crash dumps are local artifacts, not feature source.

## Feature package guidelines

Organize by feature first. The current top-level features are `auth`, `setup`, `game`, and infrastructure in `core`. `turn` and `common` are reserved architectural categories with no current production packages; create them only when actual code needs them.

| Package within a feature | Put here | Boundary |
| --- | --- | --- |
| Base package | Public service interfaces, request/result records, enums, and feature-level exceptions. Examples: `auth.AccountManagement`, `auth.SessionAuthentication`, `setup.SetupDefaults`. | Other features depend on these contracts. Document public APIs and data structures. |
| `impl` | Use-case services, internal policies, validated property holders, and implementation helpers. Group substantial tasks in subpackages, as in `auth.impl.mail`. | Keep nontrivial operations behind service objects; group related operations rather than creating a service per method. |
| `rest` | Controllers, HTTP exception advice, response annotations, and HTTP status helpers. | Translate HTTP to feature contracts and enforce the endpoint's authorization requirements. Keep business workflows and persistence transactions in services. |
| `spring` | Spring-specific adapters, callbacks, filters, and bean configuration. Examples: `auth.spring.PasswordAuthenticationProvider`, `setup.spring.SetupConfiguration`. | Adapt framework callbacks to feature behavior. Prefer this location for new framework wiring. |
| `dao` | Spring Data JDBC aggregate records, repositories, and custom repository fragment contracts. | Keep schema mapping and queries here. DAO structures may cross feature boundaries where permitted by `CODING.md`; this does not make repository-driven workflows the default public API. |
| `dao.impl` | Custom repository fragment implementations, `auth.dao.impl.RegistrationEmailQueriesImpl` and `game.dao.impl.GameQueriesImpl`. | Preserve Spring Data fragment naming/discovery conventions. |

Apply these rules when extending the tree:

- Keep dependencies between features on public base-package APIs, with the documented DAO allowance. Do not call another feature's controller or implementation; extract a public contract and verify it with the developer as required by `CODING.md`.
- Keep business code with its owning feature. Use `core` for application-wide infrastructure; introduce `common` only for demonstrated reusable code without feature ownership. Avoid generic top-level `controllers`, `services`, or `repositories` directories.
- Configuration-only binding records and lookup holders may be static nested types in their owning `spring` factory; keep public contracts/metadata and domain strategies top-level.
- Create only packages that contain code. A feature consisting of records and a bean catalog does not need placeholder services, controllers, or DAOs.
- Prefer typed, validated `@ConfigurationProperties` for related settings. Keep feature settings under an explicit `firefighters.<feature>` prefix, retaining established prefixes for existing behavior. Put application/infrastructure defaults and environment mappings in `application.yaml`, game setup defaults in its imported `game-defaults.yaml`, profile differences in the corresponding profile file, and secrets in external configuration.
- Mirror changed production packages in tests and keep fixtures under test resources. Package moves require `mvn clean test` to remove stale classes. Migrations must support both H2 and PostgreSQL; H2 tests alone do not prove PostgreSQL compatibility.
- Maintain this map when adding a feature, a service entry point, a scheduled job, a configuration prefix, or a resource namespace. Update feature design documents and the OpenAPI snapshot/client types when their contracts change; see the [API workflow](../../README.md#api-documentation).

## Component map

Bean method names below identify explicit `@Bean` definitions. Named services and controllers are discovered by component scanning unless described otherwise. A configuration prefix is a Spring property namespace, not necessarily an environment-variable prefix; the YAML files define environment aliases.

### Application and core infrastructure

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Bootstrap | `FirefightersApplication.java` | `main()` runs Spring Boot; `@SpringBootApplication` and `@ConfigurationPropertiesScan` discover application components and property records. | `spring.application`, `server` (including `server.servlet.session`), `logging` |
| Public application information | `core/`, `core/rest/` | `ApplicationController`: `GET /public/info`; response `ApplicationInfo`, values from `Constants`. | None specific; response values are code-defined. |
| JDBC and migrations | `core/spring/`, SQL and Java migration directories above | `PersistenceConfiguration.jdbcMappingContext()` disables forced identifier quoting. Spring Boot configures the datasource, JDBC repositories, and Flyway. | `spring.datasource`, `spring.flyway` |
| API description | `core/spring/OpenApiConfiguration.java`, `src/main/openapi/` | `sharedResponses()` supplies reusable OpenAPI components; `authenticationEndpoints()` documents filter-handled login/logout; `nullableEnumChoices()` preserves nullable enum choices in OpenAPI 3.1. springdoc serves `/v3/api-docs`, `/v3/api-docs.yaml`, and Swagger UI. | `springdoc`; `firefighters.openapi.output` is a test export system property set by Maven, not a runtime feature binding. |
| Public/private media | `core/spring/WebResourcesConfiguration.java` | `addResourceHandlers()` maps classpath `web/resources/` and `web/private/`. Public media caches for one hour; private responses use `no-store`. `auth.impl.SecurityConfiguration` controls access. | No dedicated media prefix; `firefighters.auth` controls security wiring. |
| Health | Boot Actuator dependency in `pom.xml`, `application.yaml` | Boot-provided `/actuator/health` and probe endpoints; no custom health controller. | `management.endpoints.web`, `management.endpoint.health`, `management.health` (mail health override in tests) |

### Accounts and authentication

All account subfeatures remain within `auth`; their separation below is a navigation aid, not a requirement for new top-level features.

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Account use cases and signup | `auth/`, `auth/impl/`, `auth/rest/` | Public `AccountManagement` is implemented by `DefaultAccountManagement`. `SignupController`: `POST /auth/signup`. `AccountExceptionAdvice` and shared response annotations handle account errors. | `firefighters.registration` via `RegistrationProperties`; recovery settings below are also consumed by the account service. |
| Login, logout, session state, and CSRF | `auth/impl/SecurityConfiguration.java`, `auth/impl/SpringSessionAuthentication.java`, `auth/spring/`, `auth/rest/AuthController.java` | Security filters handle `POST /auth/login` and `POST /auth/logout`; `AuthController` handles `GET /auth/me` and `POST /auth/me/verify`. Public `SessionAuthentication` is implemented by `SpringSessionAuthentication`. Beans: `passwords()`, `authenticationManager()`, `rememberMe()`, `csrfTokens()`, `securityContexts()`, `security()`. Adapters include `PasswordAuthenticationProvider`, `AccountUserDetailsService`, `LoginFailureHandler`, `CredentialVersionFilter`, and `AccountPrincipal`. | `firefighters.auth`: `password-max-attempts`, `password-lockout-duration` via `PasswordSecurityProperties`; `csrf-enabled` (defaults to true in code), `remember-me-seconds`, `secure-cookies` via `@Value`. Session cookie settings also use `server.servlet.session`. |
| Remembered logins and credential invalidation | `auth/spring/`, `auth/impl/RememberedLoginTransactions.java`, `auth/dao/` | `AccountRememberMeServices` is constructed by `rememberMe()`; `RepositoryPersistentTokenStore` adapts `PersistentLoginRepository`. `RememberedLoginTransactions` serializes issuance/restoration with account credential changes. `CredentialVersionFilter` is constructed in the security chain. | `firefighters.auth.remember-me-seconds`, `firefighters.auth.secure-cookies` |
| Email confirmations | `auth/rest/ConfirmationController.java`, `auth/rest/AuthController.java`, `auth/impl/DefaultAccountManagement.java`, `auth/dao/` | `GET`/`POST /users/{userid}/confirmations`; verification uses `POST /auth/me/verify`. `AccountManagement` owns code issuance/verification and uses `AccountTokenRepository` and the mail outbox. | `firefighters.registration`: `from`, `resend-delay`, `token-lifetime`, `max-attempts` |
| Profile and email/password changes | `auth/rest/ProfileController.java`, `auth/impl/DefaultAccountManagement.java`, `auth/dao/` | `GET`/`POST /users/{userid}` and `GET`/`DELETE /users/{userid}/email-change`; public `AccountManagement` and `SessionAuthentication`. Profile persistence uses `AccountProfileRepository` alongside `AccountRepository`. | `firefighters.registration` for email-change confirmation; `firefighters.auth` for password checks and sessions. No separate profile prefix. |
| Password recovery | `auth/rest/PasswordRecoveryController.java`, `auth/impl/` | `POST /users/{userid}/password-recovery` and `POST /users/{userid}/password-recovery/reset`; `AccountManagement` handles issuance/reset. | `firefighters.password-recovery` via `PasswordRecoveryProperties`: `resend-delay`, `token-lifetime`, `max-attempts` |
| Token and outbox expiry cleanup | `auth/impl/ExpiredTokenCleanup.java`, `auth/dao/` | Scheduled, transactional `ExpiredTokenCleanup.cleanup()` deletes expired account tokens and outbox jobs, preserving active resend cooldowns. Scheduling is enabled by `EmailDeliveryConfiguration`. | `firefighters.auth.token-cleanup-interval` (defaults to `1h`) |

### Transactional email delivery

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Outbox persistence and delivery | `auth/impl/mail/`, `auth/dao/`, `auth/dao/impl/` | Account transactions create `RegistrationEmail` jobs. `RegistrationEmailRepository` uses the `RegistrationEmailQueries` fragment and `RegistrationEmailQueriesImpl`. `RegistrationEmailWorker.deliverPending()` orchestrates `RegistrationEmailQueue.claim()/complete()/retry()` and `ConfirmationMailer.send()`. Mail is sent outside claim/completion transactions; preserve account-before-outbox lock ordering and matching lease ownership. Despite the registration names, the outbox also handles email changes and recovery. | `firefighters.registration.delivery` via `EmailDeliveryProperties`: `poll-interval`, `retry-delay`, `lease-duration`; `firefighters.registration.from` supplies the sender; `spring.mail` supplies Boot's `JavaMailSender`. |
| Delivery scheduling | `auth/impl/mail/EmailDeliveryConfiguration.java` | Enables application scheduling. Conditional bean `registrationEmailSchedule()` calls the worker on a fixed delay. Disabling delivery removes this schedule, but leaves worker services and token cleanup available. | `firefighters.registration.delivery.enabled` (true if absent), `firefighters.registration.delivery.poll-interval` |

### Game setup

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Setup data model and defaults service | `setup/`, `setup/spring/`, `setup/impl/`; design in `docs/features/setup/` | Mutable POJOs: `RuleOptions`, `SetupOptions`, `GameplayOptions`; records: `GameConfig`, `GameSettings`, `SetupLimits`, `ModeDefaults`, `DifficultyDefaults`, `Specialist`. Public `SetupDefaults` provides `mode(GameMode)`, `difficulty(Difficulty)`, and `limits()`. `SetupConfiguration.ConfiguredSetupDefaults` is a private static nested implementation; callers do not navigate catalog maps. `SetupConfiguration.setupDefaults()` wires configuration-bound values to hardcoded mode strategies. Both modes apply difficulty presets: Family defaults to `FAMILY`, Regular to `BASIC`. Mode/difficulty option values live in YAML; specialist metadata has its own catalog service below. Definitions return mutable option copies. Public `RuleOptionsResolver.resolve(GameConfig)`, implemented by `impl.SetupOptionResolver`, returns independent effective options with user → difficulty → mode precedence and contextual hot-spot/AP defaults; saved overrides remain unchanged. The same service exposes `capacity(GameSettings)`, using `GameSettings.humans()` (actual humans, initially one) and returning runtime `PlayerCapacity` counts for current AI, occupied/empty slots, and human availability without changing configured AI. Invalid counts or insufficient space for existing humans are rejected; `validate(GameConfig)` on the same service checks configured maximum capacity, firefighter bounds, numeric values, specialist selection, and enabled-option dependencies, returning immutable `DataFieldMessage(code, field, params, message, locale)` values. Post-replacement membership remains deferred. | `firefighters.setup` via nested `SetupConfiguration.SetupProperties`: `max-players` (default 6, valid range 1–8, `SETUP_MAX_PLAYERS` environment mapping), `modes.<mode>` (`default-difficulty`, `hotspot-counts`, `options`), and `difficulties.<difficulty>` (`hotspot-bonus`, `options`). |
| Specialist metadata catalog | Public types in `setup/`; binding and lookup implementation nested in `setup/spring/SetupConfiguration.java` | `SetupConfiguration.specialistCatalog()` publishes the `SpecialistCatalog` service using its private static nested `ConfiguredSpecialistCatalog`. `get(id)` returns immutable flat numeric metadata; `all()` returns an unmodifiable list sorted by ID. Behavior and bonus-AP interpretation remain in specialist code; display text is translated by ID in clients. Invalid or missing definitions fail startup. | `firefighters.gameplay.specialists.<id>` via nested `SetupConfiguration.SpecialistProperties`: `general-ap`, `bonus-ap` (default 0), `extinguishing-multiplier` (default 1), optional `demolition-ap` and `cannon-ap`; values are in imported `game-defaults.yaml` and support profile overrides. |

Setup currently provides typed configuration, configuration-backed defaults and specialist lookup services, effective rule resolution, capacity calculations, and configuration validation. The resolver reads its non-specialist AP fallback from `firefighter.gameplay.default-ap` in `game-defaults.yaml` (shipped as 4). Game persistence is owned by `game` below; setup preparation/reads use `setup.GameSetupService`. `setup.rest.GameSetupController` serves `GET /games/{id}/setup` (owner-only during setup; all confirmed users in later phases) and confirmed-account defaults/specialist catalogs. Setup writes remain deferred.

### Game persistence and public service

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Game service and contracts | `game/GameService.java`, `game/impl/DefaultGameService.java`; `GameSummary`, `GameError`, `GameException` | Transactional creation delegates configuration preparation to public `GameSetupService`. Current lookup and authorized overviews remain in game. Flat summary includes timestamps and reuses `GameSettings`; the aggregate extends the same summary structure. Creation uses a dedicated write transaction and post-rollback active-owner conflict translation; UUID collisions and other persistence failures are preserved. `game.rest.GameController` exposes creation, current-game redirect, summary reads, and filtered/paged summary listing through `GameService.list`; `game.GameListing` returns summary content and a matching count; `game.rest.GamePage` adds the requested zero-based offset and size (1–100) to the HTTP response. `game.rest.GameExceptionAdvice` handles both game/setup adapters using the transport-only `game.rest.GameFailureResponse`, preserving safe conflict context; account persistence advice is scoped to account controllers. | Existing setup defaults; no new settings. |
| Setup service and response | `setup/GameSetupService.java`, `setup/impl/DefaultGameSetupService.java`, `setup/GameSetup.java` | Initial configuration preparation/validation, phase-authorized setup reads, selected-mode defaults as `GameConfig`, and specialist metadata. Reuses `game.dao.GameRepository`; no duplicated aggregate. `GameSetup` composes row version and configuration. | Existing setup defaults; no new settings. |
| Game aggregate | `game/dao/Game.java`, `GameRepository.java`; `game/GamePhase.java` | `Game` extends `GameSummary` for identity, lifecycle, timestamps, availability, and authoritative embedded `GameSettings`; only overrides/version/specialist projection are additional fields. Repository active-owner queries filter phases. `GameQueries` / `dao.impl.GameQueriesImpl` apply discovery visibility and filters to both database counts and bounded queries; sorting uses mapped aggregate properties. V8 uses a PostgreSQL partial index or H2 generated key; no Java ownership helper. Account deletion cascades to owned games. | Existing datasource/Flyway settings. |
| Configuration storage and projections | `setup/impl/GameOptionsSerde.java`, `game/spring/` | `GamePersistenceConfiguration` registers dialect-aware `RuleOptions` ↔ bytes conversions. `GamePersistenceCallback` validates, copies overrides, updates projections/timestamps, and preserves owner/creation time before repository saves. JSON schema 2 stores only options; reads schema-1 documents for compatibility and upgrades on save. SQL settings are not duplicated. | None new. |

### Game preview

| Component | Where | Entry points and wiring | Configuration prefixes |
| --- | --- | --- | --- |
| Anonymous preview catalog | `game/GamePreview.java`, `game/rest/GamePreviewController.java` | `GET /public/games/preview` returns an empty list placeholder. Remains an independent empty preview; protected game service/persistence are described above. | None. |

## Layout review and follow-up guidance

The feature-first structure matches the mandatory architecture layout. Keep the existing feature boundaries and extend them incrementally. The current exceptions and gaps are:

- `SecurityConfiguration` lives in `auth.impl`, `EmailDeliveryConfiguration` in `auth.impl.mail`, and the Spring-specific `SpringSessionAuthentication` adapter in `auth.impl`. These are existing locations. Place new framework wiring/adapters in the owning feature's `spring` package; consider moving existing classes only in a focused refactor with package-move checks.
- `EmailDeliveryConfiguration` enables scheduling for the whole application, including token cleanup. If scheduling grows beyond these jobs, extract shared scheduling activation into `core.spring` so its ownership is explicit. Preserve the independent delivery-enabled switch.
- When adding a controller, check the security allowlist, springdoc path matching, Vite/Nginx proxies, and client transport allowlist together; all currently include `/games` and `/games/**`.
- The combined profile-update endpoint already has a design follow-up in [BACKLOG.md](BACKLOG.md). Keep that API redesign separate from package-layout maintenance.

For documentation-only updates, check relative links, source names, configuration namespaces, and the diff. Runtime changes additionally require the relevant tests and API checks described in `AGENTS.md`.
