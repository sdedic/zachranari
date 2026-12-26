# Game setup principles

- Source: [requirements](REQ-01-GameSetup.md).
- Delivery: [implementation plan](IMPLEMENTATION-PLAN.md).
- These decisions supersede conflicting source requirements.

## Configuration

- Owner: authenticated account; immutable.
- Name: optional; default `Battle with Fire`.
- Total player capacity: humans plus AI; default 1; configurable maximum, initially 6.
- Configured AI count: default 0; range `0…capacity − 1`.
- Firefighters: default 5; range 1–8; at least total player capacity.
- Game mode: `FAMILY` or `REGULAR`; default `FAMILY`.
- Difficulty: `BASIC`, `ADVANCED`, or `HERO`; default `BASIC`.
- Enable specialists: Family default OFF; Regular default ON.
- Randomized roles: default ON.
- Extended configuration:
  - Specialists: extensible stable-ID catalog; all eight [documented types](../../GAMEPLAY.md) enabled initially.
- Players, firefighters, and specialist types remain separate concepts.
- Owner occupies one human slot.

- Game-mode bean: strategy object, option defaults, default difficulty.
- Difficulty bean: option and limit defaults.
- Game-options bean: nullable overrides, selected defaults, effective settings.
- Configure modes and difficulties through Spring configuration.

## AI policies

- `P`: capacity; `H`: current humans; `C`: configured AI; `A`: current AI.
- Enforce `1 <= H <= P`, `0 <= C <= P − 1`, and `H + A <= P`.
- `REPLACE`: humans may replace AI; `0 <= A <= C`; initially `A = C`; available user slots: `P − H`.
- `STRICT`: `A = C`; available user slots: `P − H − C`.
- `AUTOFILL`: `A = P − H`, minimum `C`; available user slots: `P − H − C`.
- Available user slots include replaceable AI slots.
- Capacity and policy changes must accommodate existing humans.
- Membership and occupancy updates must be atomic.

## Strategies

- Group behavior into Family and Regular strategy objects.
- Select the strategy object through game mode.
- Initial fire: Family fixed locations; Regular randomized explosions.
- Initial rescue tokens: Family fixed locations; Regular random eligible squares.
- Victim rescue: Family any exterior square; Regular ambulance location.
- Replacement validation: Family clears smoke/fire and permits firefighters; Regular requires no smoke/fire, firefighter, or existing token.
- Invalid replacement: Family rerolls existing-token squares; Regular follows placement arrows and rerolls on a loop.
- Injury destination: Family nearest ambulance station; Regular actual ambulance.
- Fire resolution: Family baseline sequence; Regular hazards and flare-ups before casualties.
- Exterior-victim vulnerability follows the rescue strategy.
- Strategies contain behavior; options contain switches and numeric limits.

## Options and limits

- Maintain defaults for Family and Regular modes.
- Specialists: Family OFF; Regular ON; available types configurable.
- Specialist switching: Family OFF; Regular ON.
- Victim treatment/escort: Family OFF; Regular ON; requires medic.
- Vehicles, transport, and water cannon: Family OFF; Regular ON.
- Hazardous materials: Family OFF; Regular ON; initial count 0 / 3.
- Hot spots: Family OFF; Regular ON.
- Initial explosions: Family 0; Regular 3.
- Difficulty hot spots: default 0 in both modes.
- Firefighter hot spots: Family 0; Regular 1–2 firefighters → 0, 3 → 2, 4–8 → 3.
- Reserve hot spots: Family 0; Regular 6.
- AP allowance: Family 4; Regular specialist catalog.
- Specialist action costs and restrictions: specialist catalog defaults.
- Lost saved AP on injury: ON in both modes.
- Clear-sector cannon requirement: ON in both modes.
- Mode defaults do not prohibit explicit option overrides.
- Validate dependencies between enabled options.
- Resolve settings: explicit override → difficulty defaults → mode defaults.
- Override `null`: inherit; boolean/number: explicit value.
- Mode/difficulty changes preserve explicit overrides; reset clears overrides.
- Keep rescue conditions and token-placement rules in strategies, not boolean options.

## Difficulty presets

- Source: [manual, page 7](https://www.ihrysko.sk/files/product_pdf/Zachranari.pdf#page=7).
- Application difficulty `ADVANCED` maps to the manual's middle level.
- Regular Basic: 3 explosions; 3 hazards; 0 difficulty hot spots; 6 reserve hot spots.
- Regular Advanced: 3 explosions; 4 hazards; 3 difficulty hot spots; 6 reserve hot spots.
- Regular Hero: 4 explosions; 5 hazards; 3 difficulty hot spots; 12 reserve hot spots.
- Each initial explosion adds a hot spot.
- Support for 7–8 firefighters extends the tabletop rules.
- Disabled hazards/hot spots suppress their preparation effects.

## Lifecycle

- Active phases: `setup`, `advertised`, `running`.
- Terminal phases: `terminated`, `abandoned`.
- One active owned game per user.
- Creation persists a private `setup` game.
- Advertise: validate saved setup; `setup → advertised`.
- Retract: `advertised → setup`.
- Abandon: retain data; enter `abandoned`; release active ownership atomically.
- Repeated abandonment preserves terminal state, including `terminated`.
- Retained games remain readable with authorization.
- Restart: owned setup only; save defaults; retain ID and owner.
- Reset: local defaults until saved.
- Terminal games cannot reopen.

## REST

- Require confirmed authentication; mutations require ownership and CSRF.
- Restrict full setup to its owner; expose advertised summaries to confirmed users.
- `GET /games/options`: defaults, limits, specialists, policies, presets, rule descriptions.
- `GET /games/options/levels/{id}`: level default options
- `POST /games`: create in setup; `201`; summary body; `Location: /games/{id}`.
- `GET /games/current`: `303` to active owned game; `404` if absent; no creation.
- `GET /games`: visible summaries; support `?phase=advertised`; exclude others' private setups.
- `GET /games/{id}`: mandatory settings and current slot summary.
- `DELETE /games/{id}`: abandon; `204`; repeated terminal deletion is a no-op.
- `GET /games/{id}/setup`: full configuration.
- `PUT /games/{id}/setup`: replace configuration; check version; return saved setup.
- `PUT /games/{id}/advertise`: advertise; `204`; already advertised is a no-op.
- `DELETE /games/{id}/advertise`: retract; `204`; already setup is a no-op.
- Reject advertisement operations on running/terminal games with `409`.
- Errors: invalid settings `400`; ownership `403`; missing `404`; stale writes, duplicate ownership, invalid transitions `409`.
- Preserve existing anonymous/pending-account authentication responses.
- Reserve `/games/{id}/members` for membership.

## Representations

- Plain JSON; no links or envelopes.
- Summary: `id`, `ownerId`, `name`, `phase`, `playerCount`, `configuredAiPlayerCount`, `aiPolicy`, `aiPlayerCount`, `availableUserSlots`, `firefighterCount`, `gameMode`, `difficulty`, `randomizedRoles`.
- Setup: editable mandatory settings, `version`, `availableRoles`, `overrides`.
- Owner, phase, occupancy, and timestamps are server-managed.
- Configured AI and current AI counts remain distinct.
- `availableUserSlots` counts additional permitted humans, including AI replacement.
- HTTP specialist representation: stable-ID array.

## Data and persistence

- Alternative A: flat typed POJO; explicit rules; simple contracts; larger flat model.
- Alternative B: nested typed configuration; general/crew/rule groups; strong typing; proposed baseline.
- Alternative C: typed core and option catalog; keyed rules; flexible catalog; weaker typing.
- Specialist storage: space-delimited IDs for A/B; permanent bit assignments for C.
- Use Spring Data JDBC and additive Flyway migrations.
- Game aggregate: UUID, owner, phase, timestamps, optimistic version.
- Store versioned UTF-8 configuration JSON in H2 `BLOB` / PostgreSQL `BYTEA`.
- Project mandatory attributes into queryable SQL columns.
- Keep human/AI occupancy, assigned/empty slots, and available user slots queryable.
- Update JSON, projections, counts, and phase atomically.
- Enforce one active owner with a checked nullable unique active-owner key.
- Avoid per-specialist columns and database JSON-function dependencies.

## UI

- Protected `/web/games/...` routes; reusable General/Advanced tabs.
- Mock A: compact panel; horizontal tabs; persistent action footer.
- Mock B: mission briefing; tabs and prominent summary.
- Mock C: command workspace; vertical tabs and settings cards.
- Each mock: offline HTML; embedded CSS; system fonts; no external assets.
- Cover both tabs, existing-game choices, advertised summary, AI policies, difficulty effects, and failures.
- Include mobile layouts, labels, keyboard focus, and green/cream/amber styling.

## Open and deferred

- Open: default AI policy; `STRICT` remains a proposal.
- Open: retention timeout and physical-cleanup schedule.
- Proposed baseline: setup-only editing; unique specialists; enough types for every firefighter when specialists are enabled.
- Deferred: joining, member parameters, departures, AI replenishment, running-game replacement, voting, AI behavior, board initialization, gameplay.
- Update the singular game path in [architecture](../../ARCHITECTURE.md).
