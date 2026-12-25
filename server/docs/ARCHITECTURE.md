# Peristence
Spring JDBC and DAOs are used to fetch data from DB. 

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
- `/game/{gameId}`: representation of game, game collection, game actions
- '/acutator/*': spring actuator exposed. 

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
 