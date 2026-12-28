# Basic setup for a new game

Agreed [principles](PRINCIPLES.md) supersede conflicting source requirements; see [design notes](DESIGN.md) for implementation details and follow-up topics.

## Game configuration

Mandatory:
- Owner. Authenticated account ID, fixed; occupies one human slot.
- Name (optional). Default name = "Battle with Fire"
- Number of players. Total humans plus AI; default 1, range 1-6; highest value configurable in Spring config
- Actual human players (`humans`). Default 1, including the owner; server-managed.
- Configured AI players. Default 0. Min: 0. Max: Number of players - 1; distinct from current AI occupancy.
- AI policy: `REPLACE`, `STRICT`, or `AUTOFILL` (default). See [capacity rules](PRINCIPLES.md#ai-policies).
- Number of firefighters. Default 5, range 1-8; at least total player capacity.
- Game mode (see [gameplay](../../GAMEPLAY.md))
  - Family (`FAMILY`, default)
  - Regular (`REGULAR`)
- Difficulty: `FAMILY`, `BASIC`, `ADVANCED`, or `HERO`; default `FAMILY` for Family mode and `BASIC` for Regular mode; see [presets](PRINCIPLES.md#difficulty-presets).
- Enable specialists: Family default OFF; Regular default ON.
- Randomized roles yes/no (default ON): will randomly assign roles to available players

Optional:
- Present specialist types: for each of the eight types in [gameplay](../../GAMEPLAY.md) yes/no; all enabled initially; stable IDs
  - anticipate additional roles, do not hardcode in columns
  - roleset represented as a stable-ID array in HTTP; the same JSON storage is proposed in [design](DESIGN.md#specialist-representation), replacing string/bit-mask alternatives
  - numeric specialist metadata is Spring configuration under `firefighters.gameplay.specialists`; behavior and bonus-AP interpretation remain in code. Numeric definitions are not per-game user overrides; clients translate names/descriptions using stable IDs

- Rescue conditions follow the game-mode strategy
- Hazardous material on/off
- Lose saved AP on injury on/off (default ON)
- Hot spots on/off
- Water cannon requires clear sector on/off (default ON)
- Changing specialization on/off
- Rescue token placement follows the game-mode strategy

Option defaults, dependencies, and numeric limits follow [principles](PRINCIPLES.md#options-and-limits). Nullable overrides inherit; explicit values override difficulty defaults, then mode defaults in either mode. Family mode defaults to Family difficulty; Regular mode defaults to Basic. All difficulty presets are available with either mode. Mode/difficulty changes preserve overrides; reset clears them.

## Game config Persistence
- Game configuration is represented as POJO. 
- Store human occupancy, configured AI count, and searchable, indexed available user slots for player discovery. Compute current AI and occupied/empty totals on demand; total capacity is already a base setting.
- Base settings are persisted once in SQL; rule overrides use versioned UTF-8 JSON in H2 `BLOB` / PostgreSQL `BYTEA`. Reconstruct configuration from both; update settings, overrides, counts, and phase atomically with optimistic locking.
- Mandatory attributes must be searchable by a DB query

## Game status
Game can be in different phases:
- setup: basic setup, the game is not advertised to other players 
- advertised: confirmed users can see the game summary; joining is deferred
- running: game started
- terminated: the game ended. Terminal state.
- abandoned: the owner abandoned the game. Terminal state; departures and voting are deferred.

Active phases are setup, advertised, and running. Terminal games cannot reopen; retained games remain readable with authorization.

## Abandoning a game
- Use `DELETE /games/{id}` to abandon a game; require confirmed authentication, ownership, and CSRF.
- Abandonment transitions the game to the terminal `abandoned` state; it does not physically delete the game or its stored data.
- Repeating DELETE on an abandoned game leaves it abandoned. A game already in the terminal `terminated` state remains terminated.
- Return `204 No Content` once the operation is complete; release active ownership atomically.

## Interactions
A confirmed user may create a new game; creation persists a private setup.
- at most one active owned game per user; enforce this in the database.
- with an existing game, the user may choose to 
  - continue, 
  - abandon 
  - restart creation for owned games in setup mode: save defaults, retaining ID and owner

Within the game setup
- Tabbed panel for setup 
- General tab: basic settings
- Advanced: optional settings
- Abandon - cancels the game
- Reset - restores local defaults until saved

Advertise saved setup:
- validate settings, then transition setup → advertised; retract returns advertised → setup

Advertised phase panel
- stub only, summarizes game settings.
- will be implemented later.

## Considerations
- Game setup panels should anticipate embedding in the next phase (more tabs)
  - Setup-only editing remains a proposed baseline. Specialist selection requires unique known IDs and, when enabled, enough distinct types for every firefighter; assignments use each type at most once.
- Preserve existing anonymous preview and pending-account authentication boundaries; full setup is owner-only in setup and readable by all confirmed users in advertised, running, terminated, and abandoned phases.
- Use protected `/web/games/...` routes and the plural `/games` API; the full [REST contract](PRINCIPLES.md#rest) and [representations](PRINCIPLES.md#representations) need a separate expansion (see [follow-up notes](DESIGN.md#requirements-follow-up)).
- Retention timeout and physical cleanup remain open; membership, AI behavior, board initialization, and gameplay are deferred.
