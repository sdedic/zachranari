# Persistence
Spring Data JDBC and DAOs are used to fetch data from DB. Use additive Flyway migrations compatible with H2 and PostgreSQL. Shared migrations live in `db/migration`; database-specific SQL lives in `db/vendor/{vendor}`, selected through `spring.flyway.locations`. V6 remains Java pending the backlog rework.

## Configuration

- `src/main/resources/application.yaml` holds application/infrastructure settings and imports the required `classpath:game-defaults.yaml` through `spring.config.import`.
- `src/main/resources/game-defaults.yaml` owns game setup settings under `firefighters.setup` (player limits, mode option defaults, and difficulty presets), plus numeric specialist metadata under `firefighters.gameplay.specialists`. Keep these values in that file rather than duplicating them in `application.yaml`.
- Spring Boot also loads `game-defaults-{profile}.yaml` variants for active profiles, such as `game-defaults-local.yaml` or `game-defaults-test.yaml`. Profile-specific values override the imported base defaults; normal external configuration, environment, and command-line overrides remain available.
- Difficulty presets are applied uniformly in either game mode. Family mode defaults to `Difficulty.FAMILY` (zero preparation counts); Regular mode defaults to `Difficulty.BASIC` and may also select `FAMILY` without changing its gameplay rules.
- `setup.spring.SetupConfiguration` is the single bean factory for setup data. It registers nested configuration-property records explicitly and keeps its two lookup implementations as private static nested classes. Public service contracts and metadata records remain top-level; gameplay strategies and use-case services stay separate.
- `SetupConfiguration.SetupProperties` binds the same property paths across these files. Runtime callers obtain typed defaults through `SetupDefaults.mode(GameMode)` and `SetupDefaults.difficulty(Difficulty)`; no custom YAML loader is needed.

- `SpecialistCatalog` supplies immutable specialist metadata through `get(id)` and an ID-sorted, read-only `all()` list. Spring binds the definitions through `SetupConfiguration.SpecialistProperties`; `SetupConfiguration` publishes the catalog. Keep display translations in the client and specialist-specific behavior in code; YAML contains only shared numeric parameters.
- `GameConfig` and `GameSettings` are records. `players` is total capacity and `humans` is actual human occupancy including the owner (initially one, server-managed). Settings edits construct replacement values; nullable rule overrides remain mutable `RuleOptions` for merging. Copy options when isolating drafts or snapshots because the configuration record is only shallowly immutable.
- `firefighter.gameplay.default-ap` in `game-defaults.yaml` configures the AP fallback when specialists are disabled and merged AP remains unset (shipped as 4).
- `RuleOptionsResolver.resolve(GameConfig)` returns independent mutable effective options with precedence user override → difficulty → mode. It resolves unset contextual hot spots and AP without changing saved overrides or shared defaults; disabled features retain their counts. `validate(GameConfig)` on the same service returns immutable field-path/error-code violations for configured limits, capacity compatibility, specialist selection, nonnegative numbers, and enabled-option dependencies without changing overrides or defaults.
- `RuleOptionsResolver.capacity(GameSettings)` computes setup AI occupancy, occupied/empty slots, and human availability as a `PlayerCapacity` record. It preserves configured AI and rejects counts that cannot fit existing humans. REPLACE starts with configured AI; membership after replacements/departures must use actual assignments. The result is a runtime calculation, separate from persisted settings and the flat REST summary.

## Game persistence

- `game.dao.Game` extends immutable-field `GameSummary`, sharing identity, lifecycle, timestamps, availability, and one embedded `GameSettings`. It adds optimistic version, effective specialist projection, and rule overrides; `config()` derives configuration without duplicate settings. `GameRepository` filters owner/active phases and supports discovery.
- `game.spring.GamePersistenceCallback` validates and rebuilds projections before each transactional repository save; owner and creation time remain fixed. `GamePersistenceConfiguration` registers dialect-aware binary conversions through `setup.impl.GameOptionsSerde`. Schema 2 stores only options in the existing BLOB/BYTEA column; schema-1 documents remain readable and upgrade on save.
- JSON storage schema and optimistic row version are separate. Do not persist resolved defaults, HTTP version, or computed current AI. `game.GameService` / `game.impl.DefaultGameService` own creation, current-game lookup, and authorized summaries. `setup.GameSetupService` / `setup.impl.DefaultGameSetupService` own initial configuration preparation, phase-authorized setup reads, defaults, and specialist metadata. Game creation uses the public setup contract and its own write transaction, suspending any caller transaction. Active-owner conflict checks run after rollback; other database failures propagate. Setup reads reuse the game DAO. Game/setup REST adapters derive requester identity from Spring authentication; `/games` and `/games/**` require a confirmed player, and mutations require CSRF. Shared game advice maps service/binding errors separately from account-scoped advice. Phase transitions remain for later milestones.

## REST rules
Stateful objects in the game must be represented as resources. Examples:
- games, users
- players in the game (user, role in the game, ...)
- game turns, player commands in the game turn, events that happen in the game turn
- Accounts, pending confirmations etc are also stateful objects.

Nested Enumerations must be `@Schema` annotated to appear as OpenAPI enumerated type.

# Keep features separate:
Keep different features in separate services
- Account management
- Game listing, overview, management
- Game setup
- Game player assignment
- Gameplay (will be detailed later)
- In-game chat
- Out-of-gameplay notifications (i.e. player left game)

## REST layout
- `/auth`: authentication-related resources
- `/auth/login`, `/auth/logout`, `/auth/signup` main auth actions
- `/auth/me` a short status
- `/users/{userid}`: user profile; user profile actions. Collection of users.
- `/games`: game creation and visible summaries, including `?phase=advertised`
- `/games/options/defaults?mode={mode}&level={level}`: mode required; omitted level uses the mode's configured default difficulty; returns defaults for the selected combination
- `/games/options/specialists`: specialist definitions, separate from configuration defaults and selected role IDs
- `/games/current`: redirect to the active owned game; never creates a game
- `/games/{id}`: implemented GET returns mandatory settings and slot summary; planned DELETE abandons the game
- `/games/{id}/setup`: implemented GET is owner-only during setup and readable to confirmed users in later phases; planned versioned PUT replaces settings for the owner
- `/games/{id}/advertise`: planned PUT advertises saved setup; planned DELETE retracts it
- `/games/{id}/members`: reserved for deferred membership operations
- `/actuator/health` and its probe subpaths: implemented operational health endpoints.

Game representations use plain JSON without links. `GET /games` returns `{content, offset, size, totalElements}` for bounded discovery; single resources have no envelopes. Listing applies `(owner = requester OR phase IN advertised/running/terminated/abandoned)` before all filters and counts, supports any zero-based result offset and a size of 1–100 summaries, allowlisted summary sorting, and phase/owner/mode/difficulty/name/minimum-availability filters. Creation returns `201` with a summary and `Location`; current-game lookup returns `303` or `404`. Planned abandon/advertise/retract operations return `204` with the idempotency rules in the requirements. Invalid settings return `400`, ownership violations `403`, missing resources `404`, and stale writes, duplicate active ownership, or invalid transitions `409`.

## Mandatory structure
- each feature goes to a separate folder
  - auth: authentication
  - setup: game setup
  - game: overall game
  - turn: individual turn logic
  - common: common reusable classes
  - core: core infrastructure

For each feature:
- base package: public API, structures
- "impl": implementation details, service implementations
  - per-task subpackages
- "rest": controllers, HTTP exception advice and status helpers
- "spring": implementation of Spring services/callbacks
- "dao": DAOs for the feature

## Authentication
- CSRF token is issued as a cookie, and checked in non-read operations
- Authenticated client gets a persistent token remembered for auto-login
- /auth/* contains endpoints and can be accessed by anonymous
- /web/resources/* contains resources, can be accessed anonymously
- /web/private/* contains resources that require an authenticated user
- `/web/games/...` contains protected game pages with a reusable phase shell and General/Advanced setup tabs.
- Game APIs require confirmed authentication; mutations require ownership and CSRF. Summaries and full setup are owner-only in the setup phase; advertised, running, terminated, and abandoned games are readable by any confirmed user. Retained games remain readable with authorization.
- Preserve existing anonymous preview and pending-confirmation authentication boundaries.
