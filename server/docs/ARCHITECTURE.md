# Persistence
Spring Data JDBC and DAOs are used to fetch data from DB. Use additive Flyway migrations compatible with H2 and PostgreSQL.

## REST rules
Stateful objects in the game must be represented as resources. Examples:
- games, users
- players in the game (user, role in the game, ...)
- game turns, player commands in the game turn, events that happen in the game turn
- Accounts, pending confirmations etc are also stateful objects.

Nested Enumerations must be `@Schema` annotated to appear as OpenAPI enumerated type.

## REST layout
- `/auth`: authentication-related resources
- `/auth/login`, `/api/auth/logout`, `/api/auth/signup` main auth actions
- `/auth/me` a short status
- `/users/{user}`: user profile; user profile actions. Collection of users.
- `/games`: game creation and visible summaries, including `?phase=advertised`
- `/games/options/defaults?mode={mode}&level={level}`: setup defaults for a mode, difficulty level, or combination
- `/games/current`: redirect to the active owned game; never creates a game
- `/games/{id}`: mandatory settings and slot summary; DELETE abandons the game
- `/games/{id}/setup`: owner-only full configuration; versioned PUT replaces settings
- `/games/{id}/advertise`: PUT advertises saved setup; DELETE retracts it
- `/games/{id}/members`: reserved for deferred membership operations
- '/acutator/*': spring actuator exposed. 

Game representations use plain JSON without links or envelopes. Creation returns `201` with a summary and `Location`; current-game lookup returns `303` or `404`. Abandon/advertise/retract return `204` with the idempotency rules in the requirements. Invalid settings return `400`, ownership violations `403`, missing resources `404`, and stale writes, duplicate active ownership, or invalid transitions `409`.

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
- Game APIs require confirmed authentication; mutations require ownership and CSRF. Full setup is owner-only; advertised summaries are visible to confirmed users. Retained games remain readable with authorization.
- Preserve existing anonymous preview and pending-confirmation authentication boundaries.
