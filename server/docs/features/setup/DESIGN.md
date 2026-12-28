# Game setup design

- Scope: configure, validate, save, advertise, retract, and abandon an owned game.
- Status: setup rules, persistence, M4 contracts, and separate game/setup services implemented; REST and setup UI planned.
- Sources: [principles](PRINCIPLES.md), [requirements](REQ-01-GameSetup.md), [delivery plan](IMPLEMENTATION-PLAN.md), [gameplay defaults](../../GAMEPLAY.md#difficulty-presets).

## Revised configuration proposal

| Type | Function / shape |
| --- | --- |
| `GameSettings` record | `name`, `players`, `humans`, `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles` |
| `GameConfig` record | Configuration only: `core: GameSettings`, `options: RuleOptions`; reused for resolved defaults |
| `setup.GameSetup` response | Composes `Game.version` and `GameConfig`; JSON unwrapping preserves `{version, core, options}` |
| `RuleOptions` | Mutable `setup: SetupOptions` and `gameplay: GameplayOptions` |
| `SetupOptions` | Nullable `roles: List<String>`; Integer `hazardCount`, `explosions`, `hotspotCount`, `reserveHotSpots` |
| `GameplayOptions` | Nullable Boolean `specialists`, `switching`, `treatment`, `vehicles`, `transport`, `cannon`, `clearSector`, `hazards`, `hotSpots`, `loseSavedAp`; Integer `ap` |
| `GameSummary` class | Shared identity, lifecycle, creation/update timestamps, `available`, and one `GameSettings`; base settings flatten in JSON |
| `Game` class | Extends `GameSummary`; adds row version, effective specialist projection, and rule overrides. Builds `GameConfig` on demand. |
| Specialist metadata call | ID-sorted `List<Specialist>` independently of defaults; selection stays in `options.setup.roles` |
| `GameError` | Stable `code`, English `message`, field `issues`; `GameException` adds the transport-independent failure category |

- Selected structure: shared base settings plus exactly two option groups; short names, no legacy aliases or separate effective-options/update wrappers.
- Records fix references; `GameConfig.options` remains mutable. Copy options to isolate drafts/snapshots; replace records when editing settings.
- Missing/null core and option groups normalize to defaults/empty groups. Supplied JSON `core` requires its primitive fields; Java no-argument defaults do not fill partial JSON.
- Null leaves inherit; false, zero, and empty roles are explicit. Role lists are copied on input but mutable through getters.
- Reuse `RuleOptions` for overrides, defaults, and effective values. `mergeFrom` overlays non-null leaves; copy constructors isolate mutable groups/lists.
- Planned creation: empty request body uses defaults; an optional `GameSettings` body supplies initial base settings. Human occupancy stays server-managed; rule overrides start empty.
- Planned HTTP: plain JSON, flat summary, phase-authorized full setup. Reject writes to server-managed/computed properties; obtain `humans` from server state. Optional computed `effective` is read-only and not persisted.

## Game and setup services

- `game.GameService` / `game.impl.DefaultGameService`: transactional creation, current-game lookup, and authorized overviews.
- `setup.GameSetupService` / `setup.impl.DefaultGameSetupService`: initial configuration, phase-authorized setup reads, defaults, and specialist metadata. `GameSetup` belongs to setup.
- Creation delegates to the public setup service; setup reads reuse the existing game DAO. No cross-feature implementation dependencies or duplicate aggregates.
- Controllers supply trusted confirmed identity; each service enforces its own access rules. Setup preparation initializes one human and empty overrides.
- Reads use stored projections/overrides and never save. Defaults return `GameConfig` resolved for initial base settings; specialist definitions use a separate call. Neither writes.
- Creation suspends caller transactions and commits its own write transaction. After a unique-key failure rolls back, confirm the attempted UUID is absent and another active game exists for the owner before reporting ownership conflict. Both precheck and race conflicts carry the existing `GameSummary` in `GameException.data`; other failures leave data null. Other database errors propagate.
- Read representations and service authorization are complete, including retained phases and storage-preserving reads. REST/security adapters and contract publication remain in steps 5–6.

## Resolution and defaults

- `RuleOptionsResolver` owns `resolve(GameConfig)`, `capacity(GameSettings)`, and `validate(GameConfig)`; implementation: `setup.impl.SetupOptionResolver`.
- `resolve`: user override → difficulty → mode → contextual fallback; return independent mutable options without changing saved overrides/defaults.
- Defaults endpoint requires `mode`; optional `level` falls back to the mode's configured default difficulty. Return the selected combination; no unfiltered catalog or difficulty-only response.
- Both modes accept all difficulties. Defaults: `FAMILY` mode → `FAMILY` difficulty; `REGULAR` → `BASIC`. Difficulty changes preparation, not mode strategy.
- Mode/difficulty changes retain overrides; reset clears them. Disabled hazards/hot spots retain counts but suppress effects.
- Resolution is not validation; missing selectors or unsupported dynamic hot-spot counts may throw.
- One `setup.spring.SetupConfiguration` factory publishes `SetupDefaults` and `SpecialistCatalog`; binding records are nested and explicitly registered, lookup implementations private/nested. Public contracts/records remain top-level.
- `SetupDefaults.mode`, `.difficulty`, `.limits`: typed lookup, independent option copies; catalog maps remain internal.
- Values: imported `game-defaults.yaml`, profile variants, normal Spring overrides. Prefixes: `firefighters.setup` and `firefighters.gameplay.specialists`. Missing definitions or invalid catalog metadata fail startup.
- Configured maximum players: default 6, supported 1–8; firefighter bounds: 1–8.

### Contextual rules and explicit decisions

- `setup.hotspotCount`: one override for the combined difficulty/firefighter contribution; explicit zero replaces the whole result.
- Fallback order: fixed difficulty value → fixed mode value → difficulty bonus + mode firefighter contribution. `FAMILY` difficulty explicitly supplies zero in either mode.
- Contributions: Basic 0, Advanced/Hero 3; Family mode 0; Regular mode 1–2 firefighters → 0, 3 → 2, 4–8 → 3.
- Initial hot spots: `explosions + hotspotCount`; reserves are separate. Counts concern firefighters, not human/AI players.
- Unresolved `gameplay.ap`: specialist-specific allowance when specialists enabled; otherwise `firefighter.gameplay.default-ap` (shipped as 4). Shipped mode defaults currently set 4 in both modes. Global AP overrides do not change restricted bonus AP or abilities.
- `treatment` enables both medic treatment and escorting treated victims. Separate `escort` removed: treatment alone has no benefit.
- Mode strategies own rescue destinations, placement/search, injury destinations, and fire resolution; these are code, not additional switches.

## AI capacity

- Default policy: `AUTOFILL`. `P` = capacity, `H` = actual humans (owner included; initially 1), `C` = configured AI, `A` = current AI.
- `aiCount` always means `C`; store no separate current-AI field in configuration, summary, or aggregate.
- Confirmed: retain configured `aiCount` as the AUTOFILL minimum; existing capacity validation and SQL constraints remain.
- Setup requires `1 <= H <= P`, `0 <= C <= P − 1`, `H + C <= P`.

| Policy | Setup current AI | Additional permitted humans |
| --- | --- | --- |
| `REPLACE` | `C` | `P − H` |
| `STRICT` | `C` | `P − H − C` |
| `AUTOFILL` | `P − H`, minimum `C` | `P − H − C` |

- `capacity` returns internal `PlayerCapacity(currentAi, occupied, empty, available)`; occupied = `H + A`, empty = `P − H − A`. Invalid counts throw `IllegalArgumentException`.
- Human availability can exceed physical empty slots. Example: AUTOFILL `P=4, H=1, C=1` → `A=3`, empty 0, available 2.
- Deferred REPLACE membership must use actual AI assignments after replacements/departures; configured counts alone cannot determine current AI. No implicit replenishment formula.

## Configuration validation

- `validate`: immutable `List<DataFieldMessage>`, empty when valid; collect independent failures against effective options without modifying overrides/defaults.
- Core message fields: `code`, `field`, optional `params`, `message`, `locale`; null message defaults to code. Setup currently leaves params/locale null.
- Fields follow `GameConfig`, including `options.setup.roles[2]`; empty field means the configuration itself. Codes are stable translation keys.
- Check configured player maximum, human/AI compatibility, firefighter bounds and count ≥ capacity, specialist IDs/sufficiency, nonnegative preparation counts/AP, and enabled dependencies.
- Cannon/transport require vehicles; treatment requires specialists and an available medic. No separate escort dependency.
- Disabled specialists skip selection sufficiency only; unknown/duplicate IDs and negative counts remain invalid. Family accepts valid explicit overrides.
- Null AP permits specialist allowances. No numeric upper bounds beyond player/firefighter limits. Null selectors report violations; unknown enums fail JSON binding.

| Code | Meaning |
| --- | --- |
| `required` | Missing configuration, mode, difficulty, or AI policy |
| `outOfRange` | Player/human/AI/firefighter count outside bounds |
| `belowPlayerCapacity` | Fewer firefighters than player capacity |
| `insufficientCapacity` | Configured AI cannot fit with existing humans |
| `unknownSpecialist` | Null, blank, or unknown case-sensitive ID |
| `duplicateSpecialist` | Repeated ID at the indicated index |
| `insufficientSpecialists` | Too few distinct known types for enabled specialists |
| `negative` | Negative preparation count or AP |
| `requiresVehicles` | Cannon/transport enabled without vehicles |
| `requiresMedic` | Treatment enabled without an available specialist medic |

## Specialist representation

- HTTP/storage selection: stable-ID array in `options.setup.roles`; null inherits all eight types, empty selects none. Types are distinct from firefighter assignments.
- IDs: `generalist`, `medic`, `commander`, `thermal`, `foam`, `hazmat`, `rescue`, `driver`.
- Selection IDs unique/known; enabled specialists require at least one distinct type per firefighter and unique assignments.
- `Specialist`: immutable `id`, `generalAp`, `bonusAp`, `extinguishingMultiplier`, nullable `demolitionAp`, nullable `cannonAp`.
- Deployment metadata only; names/descriptions translated by clients. Bonus AP defaults 0, multiplier 1, null costs inherit; explicit zero costs allowed.
- `SpecialistCatalog.get(id)`: exact case-sensitive lookup, rejects missing/unknown IDs. `all()`: immutable, sorted by ID; configuration snapshotted.
- Startup checks: nonempty catalog; IDs begin with a lowercase letter, followed by lowercase letters/digits/hyphens; positive general AP/multiplier; nonnegative bonus AP/costs.
- New abilities require code. Bonus-AP uses, treatment, commander exceptions, and driver rerolls stay hardcoded; no declarative ability sets or per-specialist SQL columns.

## Persistence and lifecycle

- Immutable-field classes `GameSummary` → `Game`: reuse identity, owner, phase, UTC timestamps, availability, and embedded `GameSettings`. Rule overrides remain mutable; copy options for drafts/snapshots.
- Base settings are authoritative SQL columns, stored once. `Game.config()` derives `GameConfig` from those settings and overrides; no duplicate settings field or JSON copy.
- The existing `config` BLOB/BYTEA column now writes `{schema: 2, options}` as UTF-8 bytes through `GameOptionsSerde`. Read legacy `{schema: 1, configuration: {core, options}}` using its options and the already synchronized SQL settings; upgrade JSON on the next save. No bulk JSON rewrite or SQL JSON functions.
- V7 stays unchanged. V8 enforces one active owner: PostgreSQL partial unique index on owner for SETUP/ADVERTISED/RUNNING; H2 generated nullable key with `UNIQUE NULLS DISTINCT`. No Java `activeOwnerId` field or synchronization.
- Active lookup filters owner and phases; discovery uses indexed `(phase, available)`. Persist effective specialist enablement for queries, not current AI or occupied/empty totals.
- Callback validates configuration, copies options, derives availability/specialist projection, preserves owner/creation time, and stamps updates. Version-checked aggregate writes remain atomic; account deletion cascades.
- Public summary snapshots include creation/update timestamps but exclude overrides and persistence-only fields. Aggregate version supplies concurrency; storage schema version is separate.
- Active phases: setup, advertised, running; terminal: terminated, abandoned. Player records will be created on advertisement; their implementation stays deferred.
- Planned workflow: create private setup; advertise saved valid setup; retract to setup. Abandon retains history/releases active ownership; repeated terminal deletion preserves state. Terminal games cannot reopen.
- Planned restart saves defaults while retaining ID/owner; reset is local until saved.
- Setup resolves against current application defaults; no defaults revision field. Future game start atomically persists read-only `effectiveOptions: RuleOptions` with running; retain overrides separately and use the snapshot thereafter, including history.
- Use additive H2/PostgreSQL-compatible migrations. Keep HTTP version, strategies, and runtime beans out of override storage.

## Setup UI direction

- Selected: [C — Command workspace](mocks/workspace/index.html), existing client shell, General/Advanced tabs, settings cards, live capacity summary.
- [A/B alternatives](mocks/index.html): reference only; [interaction checklist](mocks/README.md).
- Protected `/web/games/...` routes; confirmed authentication for game APIs, owner/CSRF checks for mutations. Endpoint/status details: [REST principles](PRINCIPLES.md#rest).

## Requirements follow-up

- Expand requirements with [AI formulas](PRINCIPLES.md#ai-policies), [options](PRINCIPLES.md#options-and-limits), [strategies](PRINCIPLES.md#strategies), and [REST representations](PRINCIPLES.md#representations).
- Open: retention/cleanup schedule; setup-only editing baseline.
- Deferred: membership, departures/replenishment, running takeover, voting, AI behavior, board initialization, gameplay.

## Summary listing

- `GET /games`: confirmed accounts; visibility is `(owner = requester OR phase IN advertised/running/terminated/abandoned)` before filters, count, sorting, and pagination.
- Optional filters combine with AND: `phase` (lowercase), exact `ownerId`, `mode`, `difficulty`, case-insensitive literal `name` substring, inclusive `minAvailable` ≥ 0.
- `offset`: zero-based first result index, default 0; any nonnegative index is allowed, independently of size. `size`: 1–100, default 20. Offsets beyond the matching collection return empty content with matching totals.
- Single HTTP sort field: `sort=field` (default `createdAt`); separate `direction=asc|desc` (default `desc`). Allowlisted fields are the 15 flat summary fields; append ascending `id` for deterministic ties unless already sorting by ID.
- Response: `{content: GameSummary[], offset, size, totalElements}`; transport type `game.rest.GamePage` adds request metadata to the `GameListing` service result.
- `game.GameFilter` and `GameService.list` own discovery semantics; the JDBC repository fragment applies visibility and filters in SQL and bounds fetched rows. Query text is bound; name-search wildcards are escaped.
- Invalid filters/offset/size/sorting: `400 game.invalidInput` with field issues. Authentication/confirmation failures remain `401`/`403`. No lifecycle transitions or anonymous discovery changes.
