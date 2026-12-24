
The client will be a React-based browser hosted application. Communication with the server will use REST APIs. Server will
notify client using SSE.

# Authentication
The game requires a login. Unauthenticated requests should be rejected with the appropriate HTTP status code. All REST API except
the initial login and (part of) resources should be allowed just for authenticated users. Some of in-game only resources, images, etc
should be also only provided for authenticated clients.

# REST API layout
- `/auth`: authentication-related resources
- `/auth/login`, `/auth/logout`, `/auth/signup` main auth actions
- `/auth/me` a short status
- `/users/{user}`: user profile; user profile actions. Collection of users.
- `/game/{gameId}`: representation of game, game collection, game actions

## REST rules
Stateful objects in the game must be represented as resources:
- games, users
- players in the game (user, role in the game, ...)
- game turns, player commands in the game turn, events that happen in the game turn
- 