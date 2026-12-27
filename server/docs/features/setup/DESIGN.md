# Game setup design notes

## Game setup design

The [setup requirements](REQ-01-GameSetup.md) follow the agreed [principles](PRINCIPLES.md). These describe the target setup architecture; implementation is delivered through the [setup plan](IMPLEMENTATION-PLAN.md).

- Model a game aggregate with UUID, immutable account owner, phase, timestamps, and optimistic version.
- Persist versioned UTF-8 configuration JSON in H2 `BLOB` / PostgreSQL `BYTEA`; project mandatory settings, human occupancy, and available user slots into queryable SQL columns. Compute current AI and occupied/empty totals on demand.
- Update JSON, projections, counts, and phase in one transaction. Enforce one active owned game per user through a checked nullable unique active-owner key.
- Keep players, firefighters, and specialist types distinct. Use configuration-backed specialist metadata and stable-ID arrays over HTTP; avoid per-specialist columns and database JSON-function dependencies.
- Keep shared base settings in `core` and two option groups in `options`: `setup` and `gameplay`. Use short field names and typed POJOs. Role selection is a stable-ID array in the setup group; specialist behavior is hardcoded.

## Setup defaults and strategies

- Bind mode and difficulty defaults from application configuration and access them through the `SetupDefaults` service. A mode supplies its strategy, option defaults, and default difficulty; a difficulty supplies preparation defaults and a hot-spot bonus. Apply the same difficulty overlay in either mode; Family mode defaults to the `FAMILY` difficulty and Regular mode to `BASIC`.
- Resolve the same `RuleOptions` POJO against selected mode/difficulty defaults; preserve overrides on mode/difficulty changes and clear them on reset. A service computes effective settings without an additional game-options wrapper.
- Use `FAMILY`/`REGULAR` modes and separate `FAMILY`/`BASIC`/`ADVANCED`/`HERO` difficulties. Strategies own rescue, token placement, injury destination, and fire resolution; options hold switches and numeric limits.
- Store only configured `aiCount`; compute current AI when needed. Apply `REPLACE`, `STRICT`, or `AUTOFILL` calculations from the principles; capacity/policy changes must accommodate existing humans.
- Default AI policy is `AUTOFILL`: current AI fills capacity not occupied by humans, with configured AI as the minimum. With default capacity 1 and the owner occupying one human slot, current AI is 0; with capacity 4, one human, and configured AI 0, current AI is 3 and available user slots are 3.
- Specialist IDs are unique in the available-type selection. When specialists are enabled, the selection must contain at least one distinct type per firefighter; assignments also use each type at most once. When specialists are disabled, retain the selection without enforcing sufficiency. Unknown and duplicate IDs remain invalid in either case. Enforcement is provided by `RuleOptionsResolver.validate(GameConfig)`.
- Retention cleanup and setup-only editing remain open as recorded in the principles.

### M2 steps 1–6 decisions and implementation

The implemented configuration uses `GameConfig` and `GameSettings` records, plus mutable `RuleOptions` with exactly two mutable groups: `SetupOptions` and `GameplayOptions`. `GameConfig` fixes its component references but its options remain mutable; isolate drafts and snapshots by copying their options. `GameSettings` contains immutable scalar/enum values, and edits create replacement settings. No-argument constructors create the application defaults; missing/null `GameConfig.core` and `options` normalize to default settings and empty overrides. When JSON supplies `core`, its primitive settings fields must be present for constructor binding; the no-argument Java defaults are not partial-JSON field defaults. Missing/null option groups become empty groups; nullable leaves inherit, while false, zero, and an empty role list remain explicit values. The role list is copied on input and remains mutable through its getter. `RuleOptions` has a deep-copy constructor and an in-place `mergeFrom` that overlays only non-null leaves. This is a structural operation; validation is provided by the resolver service.

Public `RuleOptionsResolver.resolve(GameConfig)`, implemented by the Spring service `setup.impl.SetupOptionResolver`, returns independent mutable effective options. It overlays difficulty defaults on a copy of mode defaults, then overlays user values and calculates contextual defaults. It never writes inherited values back into saved overrides or shared defaults. Replacing base settings recomputes inherited values while retaining explicit overrides; reset uses empty `RuleOptions`. Disabled hazards and hot spots retain their preparation counts. Resolution is not configuration validation: it rejects missing selections and unsupported firefighter counts needed for dynamic hot spots; call `validate(GameConfig)` for the remaining bounds and dependency checks.

Public `RuleOptionsResolver.capacity(GameSettings)`, implemented by `setup.impl.SetupOptionResolver`, returns immutable `PlayerCapacity(currentAi, occupied, empty, available)` counts without changing settings. `GameSettings.humans` supplies actual human occupancy, including the owner; it defaults to one and is server-managed. During setup, REPLACE and STRICT start with configured AI; AUTOFILL fills remaining capacity and retains configured AI as a minimum. REPLACE permits `players − humans` additional humans, including replaceable AI; STRICT and AUTOFILL permit `players − humans − aiCount`. Occupied and physically empty slots use current AI. Invalid counts or insufficient space for existing humans and configured AI throw `IllegalArgumentException`. This setup initialization requires `humans + aiCount <= players` for every policy; REPLACE membership after replacements/departures needs actual AI assignments and remains deferred. `PlayerCapacity` is an internal calculation result, not a persisted or HTTP occupancy structure. The same resolver validates configured maximum capacity and firefighter constraints through `validate(GameConfig)`.

The single `setup.spring.SetupConfiguration` bean factory publishes `SetupDefaults` and `SpecialistCatalog`. Configuration-property records are nested in that factory and registered explicitly through `@EnableConfigurationProperties`; their lookup implementations are private static nested classes. Public contracts and metadata records remain top-level, while mode strategies and use-case services remain separate. `SetupDefaults` is backed by `SetupConfiguration.ConfiguredSetupDefaults`. Its `mode(GameMode)` and `difficulty(Difficulty)` methods return the selected `ModeDefaults` and `DifficultyDefaults`; callers do not navigate catalog maps. `limits()` returns setup bounds. A separate `SpecialistCatalog` service provides `get(id)` and `all()`; its metadata records and ID-sorted list are immutable. Definitions return independent mutable option copies, so consumers can merge them without changing singleton defaults. Each `DifficultyDefaults` contains one `RuleOptions` preset, without a mode-keyed map. Apply that preset for either mode. The `FAMILY` difficulty supplies zero explosions, hazards, additional hot spots, and reserves; these preparation values live in the preset rather than the Family mode defaults. Regular-mode customizers may also select it while retaining Regular gameplay switches and strategy. Explicit user overrides can still replace either mode's values. Mode strategies currently identify the behavior boundary only; no board preparation or gameplay is implemented.

Mode option defaults, default difficulty selections, firefighter hot-spot contributions, and difficulty presets are bound from `src/main/resources/game-defaults.yaml`, imported by `application.yaml`, through `SetupConfiguration.SetupProperties`. Configuration paths include `firefighters.setup.modes.regular.options.gameplay.cannon` and `firefighters.setup.difficulties.hero.options.setup.explosions`; `game-defaults-{profile}.yaml` variants and external Spring properties can override individual values, preserving explicit false and zero. Configuration maps are internal binding/indexing details, not the public defaults API. `SetupConfiguration` only wires the bound values to hardcoded Family/Regular strategies. Missing mode/difficulty definitions and missing/negative hot-spot contribution metadata fail startup instead of silently falling back to Java literals.

The single mutable override `setup.hotspotCount` replaces separate difficulty/firefighter count overrides. Null inherits the selected difficulty preset first, then any fixed mode value. `FAMILY` explicitly supplies zero, even in Regular mode. Otherwise the resolver derives the difficulty contribution (Basic 0, Advanced/Hero 3) plus the mode contribution: Family zero, Regular firefighter contribution (1–2: 0; 3: 2; 4–8: 3). `ModeDefaults.hotspotCounts` holds firefighter contributions and `DifficultyDefaults.hotspotBonus` holds the difficulty contribution as catalog metadata, not editable rule fields. An explicit user value takes precedence, including zero. Explosion markers remain additional; reserve markers remain separate. If `gameplay.ap` remains null after merging and specialists are enabled, it retains the specialist-specific allowance; without specialists, the resolver uses `firefighter.gameplay.default-ap` from `game-defaults.yaml` (shipped as 4). The shipped mode defaults currently configure 4 AP for both modes. A global explicit AP override takes precedence; the non-savable `bonusAp` count comes from specialist metadata, while its interpretation and exceptional abilities remain in code. These are not per-game editable parameters.

`firefighters.setup.max-players` defaults to 6 and accepts 1–8, matching supported firefighter counts. `SetupLimits` exposes that configured maximum and the fixed firefighter bounds. Specialist numeric metadata is bound from `firefighters.gameplay.specialists` in `game-defaults.yaml` through `SetupConfiguration.SpecialistProperties`, then validated and snapshotted by `SetupConfiguration.ConfiguredSpecialistCatalog`. Names/descriptions are translated by clients using the stable ID. Specialist selection remains a nullable stable-ID array; the game configuration stores IDs, not copied definitions or translated text.

## Game lifecycle

- Active phases are `setup`, `advertised`, and `running`; terminal phases are `terminated` and `abandoned`.
- Creation persists private setup. Advertisement validates saved setup; retraction returns it to setup.
- Abandonment retains data and atomically releases active ownership. Repeated deletion preserves terminal state, including `terminated`; terminal games cannot reopen.
- Restart saves defaults for an owned setup game while retaining ID and owner. Reset remains local until saved.
- Joining, membership changes, running-game takeover, voting, AI behavior, board initialization, and gameplay are deferred.

## Revised configuration proposal

Use C’s top-level structure with immutable configuration/settings records, mutable nested option POJOs, short names, and shared base settings. The former flat A model and separate general/crew B layout are removed. The configuration model, defaults service, effective resolution, and setup capacity calculations are implemented; REST, persistence, and gameplay remain planned; general validation is implemented in the same resolver. Specialist behavior and restrictions are hardcoded.

### Base settings and REST summary

`GameSettings` is a record containing all base settings below. The planned `GameSummary` exposes the same base values plus identity/lifecycle metadata and searchable `available`. Records cannot be extended; construct the flat summary through composition/projection in the API milestone while preserving its top-level JSON fields. `aiCount` always means the configured AI count/minimum, in both setup and summary. Current AI is computed when needed and has no separate field or structure.

| Field | Java type | Meaning and default |
| --- | --- | --- |
| `name` | String | Optional input; default `Battle with Fire` |
| `players` | int | Total human/AI capacity; default 1; configurable maximum, initially 6 |
| `humans` | int | Actual human occupancy including the owner; default 1; server-managed |
| `aiCount` | int | Configured AI count/minimum, not current occupancy; default 0; `0…players − 1` |
| `aiPolicy` | AiPolicy | `REPLACE`, `STRICT`, or default `AUTOFILL` |
| `firefighters` | int | Default 5; range 1–8; at least `players` |
| `mode` | GameMode | `FAMILY` (default) or `REGULAR` |
| `difficulty` | Difficulty | `FAMILY` (Family mode default), `BASIC` (Regular mode default), `ADVANCED`, or `HERO`; usable in either mode |
| `randomRoles` | boolean | Random role assignment; default true |

Additional summary fields are `id` (game UUID), `ownerId` (immutable account ID), `phase`, and `available` (additional permitted humans). Player counts are flat: `players` is total capacity, `humans` is actual human occupancy, and `aiCount` is the configured count/minimum. Store internal human occupancy, then compute current AI, occupied slots, and physically empty slots as needed. The summary has no occupancy substructure.

All examples describe Regular Advanced, capacity 4, configured AI minimum 1, five firefighters, and default `AUTOFILL`. With one human, current AI is 3 and available human slots are 2. Occupied slots compute to 4 and physically empty slots to 0. Hazards and lost saved AP on injury are explicitly disabled; initial explosions are 4. Every other rule inherits.

REST-returned summary:

```json
{
  "id": "35d0cc33-0cb3-4f82-9bae-96259abfe062",
  "ownerId": "authenticated-account-id",
  "phase": "setup",
  "name": "Battle with Fire",
  "players": 4,
  "humans": 1,
  "aiCount": 1,
  "aiPolicy": "AUTOFILL",
  "firefighters": 5,
  "mode": "REGULAR",
  "difficulty": "ADVANCED",
  "randomRoles": true,
  "available": 2
}
```

### Configuration object graph

| Type | Fields |
| --- | --- |
| `GameSettings` record | `name`, `players`, actual `humans`, configured `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles` |
| `GameSummary` (planned) | Base settings exposed flat, plus `id`, `ownerId`, `phase`, `available`; no inheritance from `GameSettings` |
| `GameConfig` record | `version` (HTTP concurrency metadata), `core: GameSettings`, `options: RuleOptions`; optional read-only computed `effective: RuleOptions` |
| `RuleOptions` | `setup: SetupOptions`, `gameplay: GameplayOptions` |
| `SetupOptions` | `roles: List<String>`; nullable Integer `hazardCount`, `explosions`, `hotspotCount`, `reserveHotSpots` |
| `GameplayOptions` | Nullable Boolean `specialists`, `switching`, `treatment`, `vehicles`, `transport`, `cannon`, `clearSector`, `hazards`, `hotSpots`, `loseSavedAp`; nullable Integer `ap` |

Only two option POJOs hold editable rule values: `SetupOptions` for board/crew preparation and `GameplayOptions` for rules applied during play. `RuleOptions` just contains those two groups. No separate base-settings, occupancy, view/update, effective-options, or game-options wrapper POJOs are needed. Reuse `GameConfig` for reading and saving, and `RuleOptions` for overrides/defaults/effective values.

Group POJOs are always present; nullable leaf overrides inherit. An omitted group normalizes to its empty POJO; omitted leaves normalize to null. `setup.roles` also inherits all eight types when null/omitted, while an empty array explicitly selects none. Effective role selection is a concrete array. These are specialist types, not firefighter assignments. The core’s `randomRoles` remains a base setting in the summary.

Gameplay switches can also affect preparation: for example, disabled hazards/hot spots suppress initial placement, and `specialists` determines whether roles are assigned. They stay in `gameplay` because they enable rules for the whole game. Setup numeric values only determine initial placement and reserve supplies.

Both persisted configuration and the full setup response use this object graph. The POJO may expose computed accessors/fields where useful, but computed fields are read-only and excluded from persistence and update binding. Configure update binding on `GameConfig` to reject server-managed/computed properties; a separate update POJO is unnecessary. Record components keep the existing JSON property names; no JSON type tags or envelopes are added. Setup replacement constructs a new record instead of using setters.

Complete owner-only setup response (`core.humans` is server-managed; the future write endpoint must obtain it from current server state):

```json
{
  "version": 7,
  "core": {
    "name": "Battle with Fire",
    "players": 4,
    "humans": 1,
    "aiCount": 1,
    "aiPolicy": "AUTOFILL",
    "firefighters": 5,
    "mode": "REGULAR",
    "difficulty": "ADVANCED",
    "randomRoles": true
  },
  "options": {
    "setup": {
      "roles": [
        "generalist",
        "medic",
        "commander",
        "thermal",
        "foam",
        "hazmat",
        "rescue",
        "driver"
      ],
      "hazardCount": null,
      "explosions": 4,
      "hotspotCount": null,
      "reserveHotSpots": null
    },
    "gameplay": {
      "specialists": null,
      "switching": null,
      "treatment": null,
      "vehicles": null,
      "transport": null,
      "cannon": null,
      "clearSector": null,
      "hazards": false,
      "hotSpots": null,
      "loseSavedAp": false,
      "ap": null
    }
  }
}
```

This is the full game setup representation: all base settings, specialist selection, and 16 scalar rule overrides. All settings in the REST summary align directly with `core`, including configured `aiCount`. The summary omits private additional settings; the setup body omits owner, phase, occupancy, and timestamps. Both are plain JSON without links or resource envelopes. Persisted bytes add a storage-only wrapper shown below.

### Complete rule options and defaults

Short names take their meaning from the nested group. For example, `options.gameplay.treatment` replaces `victimTreatmentEnabled`, while `core.aiCount` replaces `configuredAiPlayerCount`. There are no duplicate old/new aliases in the proposed model.

| Rule path inside `options` | Type | Family default | Regular default |
| --- | --- | --- | --- |
| `setup.roles` | List of role IDs | All eight types | All eight types |
| `setup.hazardCount` | Integer | 0 | 3 |
| `setup.explosions` | Integer | 0 | 3 |
| `setup.hotspotCount` | Integer | 0 | Difficulty contribution + firefighter-count contribution; null derives this default |
| `setup.reserveHotSpots` | Integer | 0 | 6 |
| `gameplay.specialists` | Boolean | false | true |
| `gameplay.switching` | Boolean | false | true |
| `gameplay.treatment` | Boolean | false | true; enables treatment and escorting treated victims; requires medic |
| `gameplay.vehicles` | Boolean | false | true |
| `gameplay.transport` | Boolean | false | true |
| `gameplay.cannon` | Boolean | false | true |
| `gameplay.clearSector` | Boolean | true | true |
| `gameplay.hazards` | Boolean | false | true |
| `gameplay.hotSpots` | Boolean | false | true |
| `gameplay.loseSavedAp` | Boolean | true | true |
| `gameplay.ap` | Integer | 4 | 4; nullable deployment defaults allow the selected specialist’s general AP allowance |

`hotspotCount` is the combined extra starting hot-spot count from difficulty and firefighters, not human/AI players. A non-null user value replaces the entire combined contribution; zero is explicit. Total initial hot spots are `explosions + hotspotCount` while hot spots are enabled. `reserveHotSpots` is the supply set aside for later placement. `clearSector` is the cannon’s no-firefighters-in-target-sector requirement. `loseSavedAp` controls saved AP loss on injury. `gameplay.ap` is the existing game-wide general-purpose AP override; it does not change restricted bonus AP or specialist abilities.

Mode and difficulty defaults use the same `RuleOptions` structure for their defaults, including the complete [preset table](../../GAMEPLAY.md#difficulty-presets). In either mode, resolve explicit override → difficulty default → mode default, with no mode-specific bypass. `DifficultyDefaults` contains no mode indirection. The default combination is Family mode with Family difficulty, or Regular mode with Basic difficulty; selecting another combination is allowed. Preserve false, zero, and an empty role selection. Mode/difficulty changes keep explicit overrides; reset clears them. Evaluate disabled hazard/hot-spot effects separately without erasing saved counts. Unresolved `gameplay.ap` uses the selected specialist metadata when specialists are enabled; it need not become one global computed integer.

For this example, effective hazards and injury AP loss are false; effective explosions are 4, `hotspotCount` is 6 (3 from difficulty + 3 from five firefighters), and reserve hot spots are 6, giving 10 initial hot spots while enabled. The saved nulls remain null. Regular with specialists disabled uses the configured default AP (shipped as 4) when merged AP remains unset.

Validate capacity against the Spring-configured maximum, configured AI bounds and existing humans, firefighter bounds and count at least capacity, enum/role IDs, and nonnegative numeric limits. Later option metadata supplies descriptions, bounds, and dependency checks (for example, cannon/transport require vehicles; treatment requires an available medic). Mode defaults permit explicit overrides when dependencies are satisfied. Require unique specialist IDs and enough distinct types for every firefighter when specialists are enabled.

Rescue destination, initial fire/rescue placement, replacement validation/search, injury destination, fire-resolution order, and exterior-victim vulnerability remain [mode strategy behavior](PRINCIPLES.md#strategies), selected by `core.mode`. They are not additional boolean switches or serialized strategy classes.

### Configuration validation

`RuleOptionsResolver.validate(GameConfig)` is implemented by the existing `SetupOptionResolver`; no separate validation service is introduced. It returns an immutable `List<DataFieldMessage(code, field, params, message, locale)>`, empty for valid configuration. The shared type lives in `com.firefighters.core`; `message` defaults to `code` when null. Setup validation leaves `params` and `locale` null until translation is supplied. Field paths follow the `GameConfig` shape, including indexed roles such as `options.setup.roles[2]`; the empty path refers to a missing configuration. Codes are stable translation keys. Validation reports independent failures together, checks mode/difficulty defaults plus user overrides, and never materializes inherited values into saved overrides. Null selectors are reported without attempting unavailable contextual defaults. Unknown enum strings are rejected during JSON binding.

Checks cover configured player maximum, human/AI bounds and capacity compatibility, firefighter bounds and count at least player capacity, known unique specialist IDs, sufficient distinct known types for every firefighter when specialists are enabled, and nonnegative preparation counts and AP. Numeric upper limits beyond player/firefighter bounds are not specified. Null AP remains valid for specialist-specific allowances. Capacity compatibility reuses `capacity(GameSettings)` and its setup initialization rules.

Enabled cannon and transport require vehicles. Enabled treatment requires specialists enabled and an available `medic`. Treatment also enables escorting treated victims; there is no separate escort option. Disabled effects retain their nonnegative counts, and disabled specialists retain selection without sufficiency checks. Unknown or duplicate role IDs and negative counts remain invalid even when their features are disabled. Family mode permits custom overrides that satisfy these constraints. Specialist metadata continues to be validated at application startup.

| Code | Meaning |
| --- | --- |
| `required` | Missing configuration, mode, difficulty, or AI policy |
| `outOfRange` | Player, human, AI, or firefighter count outside its allowed range |
| `belowPlayerCapacity` | Fewer firefighters than player capacity |
| `insufficientCapacity` | Configured AI cannot fit alongside existing humans |
| `unknownSpecialist` | Null, blank, or unknown case-sensitive specialist ID |
| `duplicateSpecialist` | Repeated specialist ID at the indicated index |
| `insufficientSpecialists` | Too few distinct known types for enabled specialists |
| `negative` | Negative preparation count or AP override/default |
| `requiresVehicles` | Enabled cannon or transport without vehicles |
| `requiresMedic` | Enabled treatment without an available specialist medic |

### Specialist representation

Use the stable-ID array in `options.setup.roles` for both HTTP and stored configuration. Short IDs identify the eight shipped specialist definitions:

| Role ID | Specialist |
| --- | --- |
| `generalist` | Generalist |
| `medic` | Medic |
| `commander` | Incident commander |
| `thermal` | Thermal-imaging firefighter |
| `foam` | Foam-equipped firefighter |
| `hazmat` | Hazardous-materials technician |
| `rescue` | Rescue specialist |
| `driver` | Driver/operator |

Reject unknown or duplicate IDs. New roles require gameplay code and a new stable ID, without per-specialist database columns. The API may expose read-only numeric metadata; clients translate names/descriptions by ID. Adding a configuration entry alone does not implement a new specialist ability.

Use the flat immutable `Specialist` record: `id`, `generalAp`, `bonusAp`, `extinguishingMultiplier`, nullable `demolitionAp`, and nullable `cannonAp`. The numeric values shipped in `game-defaults.yaml` follow [gameplay](../../GAMEPLAY.md#roles-available). Configuration may override them by stable ID and profile. Bonus AP defaults to zero and the multiplier to one; omitted cost overrides stay null and inherit standard action costs. Explicit zero cost remains a value.

`SetupConfiguration` publishes a separate `SpecialistCatalog` service. `get(id)` performs an exact, case-sensitive lookup and rejects missing/unknown IDs; `all()` returns an unmodifiable list sorted by ID. The service snapshots configuration, and empty catalogs or invalid metadata fail startup. IDs use lowercase letters/digits/hyphens, beginning with a letter; general AP and the multiplier are positive, while bonus AP and explicit costs are nonnegative.

Specialist gameplay code interprets the non-savable bonus AP count and implements treatment, hazard disposal, remote reveal, commander restrictions, and driver rerolls. Do not introduce declarative special-action sets, command-target limits, or reroll metadata. Numeric deployment configuration is distinct from user-editable per-game `RuleOptions`; role selection and the game-wide `gameplay.ap` override remain the setup controls.

### Persistence and computed fields

The design retains a Spring Data JDBC aggregate:

| Aggregate field | Type and purpose |
| --- | --- |
| `id`, `ownerId` | Game UUID and immutable account identifier |
| `phase` | `setup`, `advertised`, `running`, `terminated`, or `abandoned` |
| `createdAt`, `updatedAt` | UTC timestamps |
| `version` | Optimistic locking version |
| `activeOwnerId` | Owner ID while active; null in terminal phases |
| `humans`, `available` | Stored human occupancy and searchable human availability; current AI and occupied/empty totals are computed |
| `config` | `GameConfig`, converted to versioned UTF-8 JSON bytes |

Project all `core` settings into SQL columns with the same short names; `aiCount` is always configured AI. Also project effective `gameplay.specialists`. Keep `ownerId`, phase, timestamps, version, `humans`, and `available` queryable. There is no current-AI column or duplicate `configuredAi` column. Persist `available` in a numeric SQL column and index `(phase, available)` so player discovery can filter advertised games with `available > 0` directly in SQL, without parsing configuration JSON or calculating availability per row. The JSON is authoritative for editable configuration. Its `core.humans` snapshot must stay synchronized with the aggregate human-count column; actual occupancy comes from server state. Lifecycle belongs to aggregate columns. Flatten nested POJOs into explicit JDBC columns/converters as needed; the POJO shape does not require database JSON functions or separate tables for every group.

Use a unique nullable `activeOwnerId` and a check that it equals `ownerId` in active phases and is null in terminal phases. Enforce `1 <= H <= P`, `0 <= A`, `H + A <= P`, and the [policy-specific available-slot formula](PRINCIPLES.md#ai-policies). Do not persist occupied/empty totals or duplicate total capacity in a separate occupancy structure. Available humans may exceed physically empty slots because humans can replace AI. Never trust occupancy or computed properties supplied by the client.

Compute current AI as follows; do not materialize it in the summary, configuration JSON, or aggregate columns:

- In the current setup scope, `REPLACE` starts with `A = C`; `STRICT` uses `A = C`; `AUTOFILL` uses `A = P − H` with minimum `C`.
- When deferred membership is implemented, `REPLACE` must derive current AI from actual AI assignments/member state. Configured AI and current human count alone do not determine it after replacements/departures; do not introduce implicit AI replenishment through `min(C, P − H)`.
- Compute occupied slots as `H + A` and empty slots as `P − H − A`. Keep `available` stored using the policy formulas so discovery queries remain efficient.

For each version-checked write, resolve and validate configuration, recalculate affected occupancy/projections including stored `available`, and update JSON, counts, phase, and active ownership in one transaction. Capacity, AI policy/count, and occupancy changes must keep searchable availability consistent. Use additive H2/PostgreSQL-compatible Flyway migrations; bytes map to H2 `BLOB` / PostgreSQL `BYTEA`.

The full persisted document consists of storage metadata and the exact `GameConfig` above:

```json
{
  "schema": 1,
  "configuration": {
    "core": {
      "name": "Battle with Fire",
      "players": 4,
      "humans": 1,
      "aiCount": 1,
      "aiPolicy": "AUTOFILL",
      "firefighters": 5,
      "mode": "REGULAR",
      "difficulty": "ADVANCED",
      "randomRoles": true
    },
    "options": {
      "setup": {
        "roles": [
          "generalist",
          "medic",
          "commander",
          "thermal",
          "foam",
          "hazmat",
          "rescue",
          "driver"
        ],
        "hazardCount": null,
        "explosions": 4,
        "hotspotCount": null,
        "reserveHotSpots": null
      },
      "gameplay": {
        "specialists": null,
        "switching": null,
        "treatment": null,
        "vehicles": null,
        "transport": null,
        "cannon": null,
        "clearSector": null,
        "hazards": false,
        "hotSpots": null,
        "loseSavedAp": false,
        "ap": null
      }
    }
  }
}
```

`schema` versions the JSON encoding; aggregate `version` controls optimistic locking. Setup resolves inherited values against current application defaults; there is no defaults revision field. HTTP concurrency `version`, computed `effective` previews, current AI, runtime beans, and strategies are not serialized into the configuration. The server-managed `core.humans` snapshot is included and projected into the aggregate human-count column.

### Later: effective options at game start

When game start is implemented, add server-managed `effectiveOptions` as a persisted snapshot of resolved options. Reuse `RuleOptions`; do not introduce another options POJO. Leave it absent/null before the game starts, and omit it from the current setup JSON examples and implementation scope.

At the successful transition to `running`, resolve the saved overrides against the selected mode/difficulty and current application defaults, validate them, and persist the resolved snapshot atomically with the phase transition. Preserve the editable configuration and its inheritance markers separately. A failed start must not leave a partial snapshot.

Running games use `effectiveOptions` without recalculating it when application defaults change. Retain the snapshot with terminal game history. Treat it as read-only: clients cannot submit or replace it. The optional computed `effective` field during setup remains a preview, not this persisted snapshot. This replaces the earlier defaults revision proposal; hardcoded specialist behavior remains outside configurable options.

### Defaults resources and review points

`GET /games/options/defaults?mode={mode}&level={level}` supplies defaults for a mode, difficulty level, or their combination, using the same short property paths as `RuleOptions`. Final resource payloads and exposure of limits, read-only role descriptions, policies, and validation metadata belong to the API milestone.

Restart saves base defaults and clears rule overrides, restoring all available roles through inheritance while retaining game ID and owner; local reset does the same without saving. Retain the lifecycle and authorization rules above.

The revised design combines C’s separation of core/overrides with typed nested groups and catalog metadata. It avoids catalog lookups merely to discover known fields’ Java types; adding a new scalar rule requires a POJO field, catalog metadata, and schema evolution. New specialists require code. Role-array storage, the configurable AP fallback without specialists, and specialist uniqueness/sufficiency are settled above. No HTTP API, migration, or gameplay code is introduced in M2 steps 1–6.

## Setup UI direction

Use [C — Command workspace](mocks/workspace/index.html) for implementation: the existing client shell, local General/Advanced navigation, settings cards, and live capacity summary. Keep [A — Compact panel](mocks/compact/index.html) and [B — Mission briefing](mocks/briefing/index.html) as reference alternatives, accessible through the [comparison index](mocks/index.html).

## Requirements follow-up

The requirements retain their original structure with local corrections. The following topics need new sections or fuller specifications rather than small wording changes; the linked principles remain authoritative:

- **AI capacity:** [policy formulas and occupancy invariants](PRINCIPLES.md#ai-policies) need a dedicated section distinguishing configured AI, current AI, and available human slots.
- **Rules and difficulty:** [mode defaults and override semantics](PRINCIPLES.md#options-and-limits), [preset values](PRINCIPLES.md#difficulty-presets), and [mode strategies](PRINCIPLES.md#strategies) exceed the original optional-switch list.
- **REST and representations:** the original document specifies only abandonment. Documenting all [endpoints, statuses, access rules](PRINCIPLES.md#rest), and [payload fields](PRINCIPLES.md#representations) requires a separate API contract section.
- **Design mocks:** review the [three offline concepts](mocks/index.html) and their [interaction checklist](mocks/README.md), covering AI/difficulty feedback, failure states, and accessibility from the [UI principles](PRINCIPLES.md#ui).

Retention cleanup and setup-only editing remain open. Specialist uniqueness/sufficiency is settled in the M2 decisions above; validation is implemented in `RuleOptionsResolver`.
