# Game setup principles

- Source: [requirements](REQ-01-GameSetup.md).
- Delivery: [implementation plan](IMPLEMENTATION-PLAN.md).
- These decisions supersede conflicting source requirements.

## Configuration

- Owner: authenticated account; immutable.
- Name: optional; default `Battle with Fire`.
- Total player capacity: humans plus AI; default 1; configurable maximum, initially 6.
- Actual human players: `GameSettings.humans`, including the owner; default 1; server-managed.
- Configured AI count: default 0; range `0…capacity − 1`.
- Firefighters: default 5; range 1–8; at least total player capacity.
- Game mode: `FAMILY` or `REGULAR`; default `FAMILY`.
- Difficulty: `FAMILY`, `BASIC`, `ADVANCED`, or `HERO`; Family mode defaults to `FAMILY`, Regular mode to `BASIC`. All presets may be selected with either mode.
- Enable specialists: Family default OFF; Regular default ON.
- Randomized roles: default ON.
- Extended configuration:
  - Specialists: configuration-backed numeric metadata with stable short IDs; all eight [documented types](../../GAMEPLAY.md) available initially. Available-type selection remains configurable.
- Players, firefighters, and specialist types remain separate concepts.
- Owner occupies one human slot.

- Mode defaults: strategy object, option defaults, default difficulty. Look them up with `SetupDefaults.mode(GameMode)`.
- Difficulty defaults: one preparation rule-options preset and a hot-spot bonus; no mode-keyed options. Look them up with `SetupDefaults.difficulty(Difficulty)` and apply them uniformly in either mode. The `FAMILY` preset captures Family preparation counts without changing mode gameplay switches.
- Reuse the same rule-options POJO for nullable overrides, mode/difficulty defaults, and computed effective settings; no separate game-options wrapper.
- Keep option groups mutable, with deep copying and null-aware overlay for merging defaults and explicit overrides. Catalog definitions return independent mutable copies.
- Bind mode/difficulty values from `game-defaults.yaml`, imported by `application.yaml`, under `firefighters.setup.modes` and `firefighters.setup.difficulties`, with normal Spring configuration overrides. Publish one `SetupDefaults` service instead of catalog maps or individual preset beans. Keep mode strategy implementations and specialist-specific behavior in code. Bind specialist numeric metadata from `firefighters.gameplay.specialists` in the same imported file; use `SpecialistCatalog.get(id)` and `all()` for lookup and listing.

## AI policies

- Default policy: `AUTOFILL`.
- `P`: capacity; `H`: current humans; `C`: configured AI; `A`: current AI.
- Enforce `1 <= H <= P`, `0 <= C <= P − 1`, and `H + A <= P`.
- `REPLACE`: humans may replace AI; `0 <= A <= C`; initially `A = C`; available user slots: `P − H`.
- `STRICT`: `A = C`; available user slots: `P − H − C`.
- `AUTOFILL`: `A = P − H`, minimum `C`; available user slots: `P − H − C`. Confirmed decision: retain `aiCount` as the minimum; do not ignore it for AUTOFILL.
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
- Victim treatment (including escorting treated victims): Family OFF; Regular ON; requires medic.
- Vehicles, transport, and water cannon: Family OFF; Regular ON.
- Hazardous materials: Family OFF; Regular ON; initial count 0 / 3.
- Hot spots: Family OFF; Regular ON.
- Initial explosions: Family 0; Regular 3.
- `setup.hotspotCount`: one nullable user override for additional initial hot spots, separate from explosion markers and reserves.
- Default `hotspotCount`: the `FAMILY` difficulty explicitly supplies 0 in either mode. Other difficulties add their contribution (Basic 0, Advanced/Hero 3) to the mode contribution: Family 0; Regular 1–2 firefighters → 0, 3 → 2, 4–8 → 3.
- A non-null `hotspotCount` replaces the combined calculated default; zero is explicit. Preserve the override when mode, difficulty, or firefighter count changes; null restores calculation.
- Reserve hot spots: Family 0; Regular 6.
- AP allowance: Family 4; Regular configured specialist metadata; retain the game-wide general AP override.
- Without specialists, an unresolved general AP allowance uses `firefighter.gameplay.default-ap` (shipped as 4).
- Specialist metadata is a flat immutable record: `id`, `generalAp`, `bonusAp`, `extinguishingMultiplier`, nullable `demolitionAp`, and nullable `cannonAp`. Bonus AP defaults to zero; its allowed uses are defined by specialist code. The multiplier defaults to one; nullable costs inherit the standard action cost.
- Numeric metadata is deployment configuration, not editable per-game options. Special actions, command exceptions, driver rerolls, and interpretation of non-savable bonus AP remain in code. Do not model declarative ability sets or command-target limits. Names/descriptions are client translations keyed by stable ID.
- Lost saved AP on injury: ON in both modes.
- Clear-sector cannon requirement: ON in both modes.
- Mode defaults do not prohibit explicit option overrides.
- Validate dependencies between enabled options.
- Resolve settings uniformly in both modes: explicit override → difficulty defaults → mode defaults. Mode selects behavior and gameplay switches; difficulty selects preparation counts.
- Override `null`: inherit; boolean/number: explicit value.
- Mode/difficulty changes preserve explicit overrides; reset clears overrides.
- Later, snapshot resolved options as server-managed `effectiveOptions` when the game starts; persist it atomically with entering `running` and use it thereafter instead of reapplying defaults. Reuse the rule-options POJO; no defaults revision field.
- Keep rescue conditions and token-placement rules in strategies, not boolean options.

## Difficulty presets

- Source: [manual, page 7](https://www.ihrysko.sk/files/product_pdf/Zachranari.pdf#page=7).
- Application difficulty `ADVANCED` maps to the manual's middle level.
- Family difficulty: 0 explosions, hazards, additional hot spots, and reserve hot spots. It is the default for Family mode and an available gentle preparation preset for Regular mode.
- Basic: 3 explosions; 3 hazards; 0 difficulty hot spots; 6 reserve hot spots.
- Advanced: 3 explosions; 4 hazards; 3 difficulty hot spots; 6 reserve hot spots.
- Hero: 4 explosions; 5 hazards; 3 difficulty hot spots; 12 reserve hot spots.
- Each initial explosion adds a hot spot.
- Support for 7–8 firefighters extends the tabletop rules.
- Disabled hazards/hot spots suppress their preparation effects.

## Lifecycle

- Active phases: `setup`, `advertised`, `running`.
- Terminal phases: `terminated`, `abandoned`.
- One active owned game per user.
- Creation persists a private `setup` game.
- Advertise: validate saved setup; `setup → advertised`. Player records will be created at this point when player persistence is implemented; that work remains deferred.
- Retract: `advertised → setup`.
- Abandon: retain data; enter `abandoned`; release active ownership atomically.
- Repeated abandonment preserves terminal state, including `terminated`.
- Retained games remain readable with authorization.
- Restart: owned setup only; save defaults; retain ID and owner.
- Reset: local defaults until saved.
- Terminal games cannot reopen.

## REST

- Require confirmed authentication; mutations require ownership and CSRF.
- Restrict private setup to its owner; allow all confirmed users to read summaries and full setup in advertised, running, terminated, and abandoned phases. This includes abandoned games that were never advertised.
- `GET /games/options/defaults?mode={mode}&level={level}`: `mode` required; `level` optional, defaulting to that mode's configured difficulty. Return defaults for the selected combination; missing/invalid mode or invalid level returns `400`.
- `GET /games/options/specialists`: separate specialist metadata call, returning the read-only ID-sorted definitions; defaults return `GameConfig` and retain selection IDs only in `options.setup.roles`.
- `POST /games`: empty body uses defaults; optional `GameSettings` body supplies initial base settings. Server initializes human occupancy to one and rule overrides to empty. Create in setup; `201`; summary body; `Location: /games/{id}`.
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
- Base settings: `name`, `players`, actual `humans`, configured `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles`; use the immutable `GameSettings` record in setup `core` and project those same values into the flat REST summary. `GameConfig` is a record whose `RuleOptions` remains mutable; create replacement records for edits and copy options to isolate snapshots.
- Summary: base settings plus `id`, `ownerId`, `phase`, `createdAt`, `updatedAt`, and `available`, all top-level. Reuse this shared structure in the persistent `Game` through class inheritance; settings exist once. `players` is capacity; `humans` is actual human occupancy; `aiCount` is configured AI. Omit current AI and any occupancy substructure; compute current AI and occupied/empty totals when needed.
- M4 decision: `GameConfig` contains only `core` and `options`. Compose a separate setup response with the aggregate row version as the single concurrency source; persisted configuration stays unchanged.
- Setup JSON: `version`, `core`, and `options`; use only two option groups, `setup` and `gameplay`, with short fields such as `options.gameplay.treatment`. Setup options control initial placement/role selection; gameplay options control rules used during play.
- POJOs may expose additional read-only computed fields; exclude these from persisted configuration and writable input.
- Owner, phase, occupancy (including `core.humans`), and timestamps are server-managed. Future write endpoints obtain human counts from current server state.
- `aiCount` has one meaning everywhere: configured AI count/minimum. Do not store or return a separate current-AI count. For deferred `REPLACE` membership, derive current AI from actual assignments, not human count alone.
- Top-level summary `available` counts additional permitted humans, including AI replacement.
- Specialist selection: stable-ID array in `options.setup.roles`; use the same JSON representation for later storage. Short IDs: `generalist`, `medic`, `commander`, `thermal`, `foam`, `hazmat`, `rescue`, `driver`.

## Data and persistence

- Follow C's top-level separation of core settings and overrides; replace the earlier flat A and general/crew B proposals with typed nested option POJOs and catalog metadata. See the [revised design](DESIGN.md#revised-configuration-proposal).
- Prefer short field names, shared base settings/summary fields, and nested POJOs for additional groups. Role-array storage replaces the previous string/bit-mask proposals.
- Use Spring Data JDBC and additive Flyway migrations.
- Game aggregate: UUID, owner, phase, timestamps, optimistic version.
- Store only versioned UTF-8 rule overrides in H2 `BLOB` / PostgreSQL `BYTEA`; SQL base settings are authoritative. Reconstruct `GameConfig` on demand; read legacy full-configuration JSON without duplicating its settings in Java.
- Project mandatory attributes into queryable SQL columns.
- Store human occupancy, configured `aiCount`, and available user slots in SQL; `GameConfig.core` reuses those same settings. Keep `available` searchable in an indexed SQL column for player discovery; compute current AI and occupied/empty totals instead of storing them.
- Update JSON, projections, counts, and phase atomically.
- Enforce one active owner in the database: PostgreSQL partial unique index for active phases; H2 generated nullable owner key with a unique constraint. No application-maintained `activeOwnerId`.
- Avoid per-specialist columns and database JSON-function dependencies.

## UI

- Protected `/web/games/...` routes; reusable General/Advanced tabs.
- Mock A: compact panel; horizontal tabs; persistent action footer.
- Mock B: mission briefing; tabs and prominent summary.
- Mock C: command workspace; vertical tabs and settings cards.
- Selected UI direction: Mock C within the existing client shell; retain A/B as reference alternatives.
- Each mock: offline HTML; embedded CSS; system fonts; no external assets.
- Cover both tabs, existing-game choices, advertised summary, AI policies, difficulty effects, and failures.
- Include mobile layouts, labels, keyboard focus, and green/cream/amber styling.

## Open and deferred

- Open: retention timeout and physical-cleanup schedule.
- Specialist selection uses unique known IDs; when specialists are enabled, require enough distinct types for every firefighter and unique assignments. Disabled specialists retain selection without requiring sufficiency.
- Proposed baseline: setup-only editing.
- Deferred: joining, member parameters, departures, AI replenishment, running-game replacement, voting, AI behavior, board initialization, gameplay.
- Update the singular game path in [architecture](../../ARCHITECTURE.md).
