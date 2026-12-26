# Game setup design notes

## Game setup design

The [setup requirements](REQ-01-GameSetup.md) follow the agreed [principles](PRINCIPLES.md). These describe the target setup architecture; implementation is delivered through the [setup plan](IMPLEMENTATION-PLAN.md).

- Model a game aggregate with UUID, immutable account owner, phase, timestamps, and optimistic version.
- Persist versioned UTF-8 configuration JSON in H2 `BLOB` / PostgreSQL `BYTEA`; project mandatory settings, human occupancy, and available user slots into queryable SQL columns. Compute current AI and occupied/empty totals on demand.
- Update JSON, projections, counts, and phase in one transaction. Enforce one active owned game per user through a checked nullable unique active-owner key.
- Keep players, firefighters, and specialist types distinct. Use hardcoded specialist definitions and stable-ID arrays over HTTP; avoid per-specialist columns and database JSON-function dependencies.
- Keep shared base settings in `core` and two option groups in `options`: `setup` and `gameplay`. Use short field names and typed POJOs. Role selection is a stable-ID array in the setup group; specialist behavior is hardcoded.

## Setup defaults and strategies

- Configure mode and difficulty beans through Spring configuration. A mode supplies its strategy, option defaults, and default difficulty; a difficulty supplies option and limit defaults.
- Resolve the same `RuleOptions` POJO against selected mode/difficulty beans; preserve overrides on mode/difficulty changes and clear them on reset. A service computes effective settings without an additional game-options wrapper.
- Use `FAMILY`/`REGULAR` modes and separate `BASIC`/`ADVANCED`/`HERO` difficulties. Strategies own rescue, token placement, injury destination, and fire resolution; options hold switches and numeric limits.
- Store only configured `aiCount`; compute current AI when needed. Apply `REPLACE`, `STRICT`, or `AUTOFILL` calculations from the principles; capacity/policy changes must accommodate existing humans.
- Default AI policy is `AUTOFILL`: current AI fills capacity not occupied by humans, with configured AI as the minimum. With default capacity 1 and the owner occupying one human slot, current AI is 0; with capacity 4, one human, and configured AI 0, current AI is 3 and available user slots are 3.
- Retention cleanup and the proposed setup-only editing/specialist constraints remain open as recorded in the principles.

## Game lifecycle

- Active phases are `setup`, `advertised`, and `running`; terminal phases are `terminated` and `abandoned`.
- Creation persists private setup. Advertisement validates saved setup; retraction returns it to setup.
- Abandonment retains data and atomically releases active ownership. Repeated deletion preserves terminal state, including `terminated`; terminal games cannot reopen.
- Restart saves defaults for an owned setup game while retaining ID and owner. Reset remains local until saved.
- Joining, membership changes, running-game takeover, voting, AI behavior, board initialization, and gameplay are deferred.

## Revised configuration proposal

Use C’s top-level structure with typed nested POJOs, short names, and a shared base-settings object. The former flat A model and separate general/crew B layout are removed. Mode/difficulty definitions supply defaults; the known rule fields have explicit Java types and validation metadata. Specialist behavior and restrictions are hardcoded. This is a revised design proposal, not an implemented API.

### Base settings and REST summary

`SetupSettings` contains all base settings below. `GameSummary` extends that same POJO with identity/lifecycle metadata and searchable `available`. `aiCount` always means the configured AI count/minimum, in both setup and summary. Current AI is computed when needed and has no separate field or structure.

| Field | Java type | Meaning and default |
| --- | --- | --- |
| `name` | String | Optional input; default `Battle with Fire` |
| `players` | int | Total human/AI capacity; default 1; configurable maximum, initially 6 |
| `aiCount` | int | Configured AI count/minimum, not current occupancy; default 0; `0…players − 1` |
| `aiPolicy` | AiPolicy | `REPLACE`, `STRICT`, or default `AUTOFILL` |
| `firefighters` | int | Default 5; range 1–8; at least `players` |
| `mode` | GameMode | `FAMILY` (default) or `REGULAR` |
| `difficulty` | Difficulty | `BASIC` (default), `ADVANCED`, or `HERO` |
| `randomRoles` | boolean | Random role assignment; default true |

Additional summary fields are `id` (game UUID), `ownerId` (immutable account ID), `phase`, and `available` (additional permitted humans). Player counts are flat: `players` is total capacity and `aiCount` is the configured count/minimum. Store internal human occupancy, then compute current AI, occupied slots, and physically empty slots as needed. The summary has no occupancy substructure.

All examples describe Regular Advanced, capacity 4, configured AI minimum 1, five firefighters, and default `AUTOFILL`. With one human, current AI is 3 and available human slots are 2. Occupied slots compute to 4 and physically empty slots to 0. Hazards and lost saved AP on injury are explicitly disabled; initial explosions are 4. Every other rule inherits.

REST-returned summary:

```json
{
  "id": "35d0cc33-0cb3-4f82-9bae-96259abfe062",
  "ownerId": "authenticated-account-id",
  "phase": "setup",
  "name": "Battle with Fire",
  "players": 4,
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

| POJO | Fields |
| --- | --- |
| `SetupSettings` | `name`, `players`, configured `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles` |
| `GameSummary extends SetupSettings` | `id`, `ownerId`, `phase`, `available` |
| `SetupConfig` | `version` (HTTP concurrency metadata), `core: SetupSettings`, `options: RuleOptions`; optional read-only computed `effective: RuleOptions` |
| `RuleOptions` | `setup: SetupOptions`, `gameplay: GameplayOptions` |
| `SetupOptions` | `roles: List<String>`; nullable Integer `hazardCount`, `explosions`, `difficultyHotSpots`, `firefighterHotSpots`, `reserveHotSpots` |
| `GameplayOptions` | Nullable Boolean `specialists`, `switching`, `treatment`, `escort`, `vehicles`, `transport`, `cannon`, `clearSector`, `hazards`, `hotSpots`, `loseSavedAp`; nullable Integer `ap` |

Only two option POJOs hold editable rule values: `SetupOptions` for board/crew preparation and `GameplayOptions` for rules applied during play. `RuleOptions` just contains those two groups. No separate base-settings, occupancy, view/update, effective-options, or game-options wrapper POJOs are needed. Reuse `SetupConfig` for reading and saving, and `RuleOptions` for overrides/defaults/effective values.

Group POJOs are always present; nullable leaf overrides inherit. An omitted group normalizes to its empty POJO; omitted leaves normalize to null. `setup.roles` also inherits all eight types when null/omitted, while an empty array explicitly selects none. Effective role selection is a concrete array. These are specialist types, not firefighter assignments. The core’s `randomRoles` remains a base setting in the summary.

Gameplay switches can also affect preparation: for example, disabled hazards/hot spots suppress initial placement, and `specialists` determines whether roles are assigned. They stay in `gameplay` because they enable rules for the whole game. Setup numeric values only determine initial placement and reserve supplies.

Both persisted configuration and the full setup response use this object graph. The POJO may expose computed accessors/fields where useful, but computed fields are read-only and excluded from persistence and update binding. Configure update binding on `SetupConfig` to reject server-managed/computed properties; a separate update POJO is unnecessary. Inheritance here describes POJO reuse; it adds no JSON type tags or envelopes.

Complete owner-only setup response and writable replacement shape (no computed fields in this example):

```json
{
  "version": 7,
  "core": {
    "name": "Battle with Fire",
    "players": 4,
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
      "difficultyHotSpots": null,
      "firefighterHotSpots": null,
      "reserveHotSpots": null
    },
    "gameplay": {
      "specialists": null,
      "switching": null,
      "treatment": null,
      "escort": null,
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

This is the full game setup representation: all base settings, specialist selection, and 17 scalar rule overrides. All settings in the REST summary align directly with `core`, including configured `aiCount`. The summary omits private additional settings; the setup body omits owner, phase, occupancy, and timestamps. Both are plain JSON without links or resource envelopes. Persisted bytes add a storage-only wrapper shown below.

### Complete rule options and defaults

Short names take their meaning from the nested group. For example, `options.gameplay.treatment` replaces `victimTreatmentEnabled`, while `core.aiCount` replaces `configuredAiPlayerCount`. There are no duplicate old/new aliases in the proposed model.

| Rule path inside `options` | Type | Family default | Regular default |
| --- | --- | --- | --- |
| `setup.roles` | List of role IDs | All eight types | All eight types |
| `setup.hazardCount` | Integer | 0 | 3 |
| `setup.explosions` | Integer | 0 | 3 |
| `setup.difficultyHotSpots` | Integer | 0 | 0 |
| `setup.firefighterHotSpots` | Integer | 0 | 1–2 firefighters: 0; 3: 2; 4–8: 3 |
| `setup.reserveHotSpots` | Integer | 0 | 6 |
| `gameplay.specialists` | Boolean | false | true |
| `gameplay.switching` | Boolean | false | true |
| `gameplay.treatment` | Boolean | false | true; requires medic |
| `gameplay.escort` | Boolean | false | true; requires medic treatment |
| `gameplay.vehicles` | Boolean | false | true |
| `gameplay.transport` | Boolean | false | true |
| `gameplay.cannon` | Boolean | false | true |
| `gameplay.clearSector` | Boolean | true | true |
| `gameplay.hazards` | Boolean | false | true |
| `gameplay.hotSpots` | Boolean | false | true |
| `gameplay.loseSavedAp` | Boolean | true | true |
| `gameplay.ap` | Integer | 4 | Selected specialist’s hardcoded allowance |

`firefighterHotSpots` is the extra starting hot-spot count based on firefighters, not human/AI players. `reserveHotSpots` is the supply set aside for later placement. `clearSector` is the cannon’s no-firefighters-in-target-sector requirement. `loseSavedAp` controls saved AP loss on injury. `gameplay.ap` is the existing game-wide general-purpose AP override; it does not change restricted bonus AP or specialist abilities.

Mode and difficulty beans use the same `RuleOptions` structure for their defaults, including the complete [preset table](../../GAMEPLAY.md#difficulty-presets). Resolve explicit override → difficulty default → mode default. Preserve false, zero, and an empty role selection. Mode/difficulty changes keep explicit overrides; reset clears them. Evaluate disabled hazard/hot-spot effects separately without erasing saved counts. Inherited `gameplay.ap` uses the selected hardcoded specialist definition; it need not become one global computed integer.

For this example, effective hazards and injury AP loss are false; effective explosions are 4, difficulty hot spots 3, firefighter hot spots 3, and reserve hot spots 6. The saved nulls remain null. The Regular AP default with specialists disabled is unspecified in the principles; 4 AP remains a proposal for review.

Validate capacity against the Spring-configured maximum, configured AI bounds and existing humans, firefighter bounds and count at least capacity, enum/role IDs, and nonnegative numeric limits. Option metadata supplies descriptions, bounds, and dependency checks (for example, cannon/transport require vehicles; treatment requires an available medic). Mode defaults permit explicit overrides when dependencies are satisfied. Specialist uniqueness and enough types for every firefighter remain proposed constraints.

Rescue destination, initial fire/rescue placement, replacement validation/search, injury destination, fire-resolution order, and exterior-victim vulnerability remain [mode strategy behavior](PRINCIPLES.md#strategies), selected by `core.mode`. They are not additional boolean switches or serialized strategy classes.

### Specialist representation

Use the stable-ID array in `options.setup.roles` for both HTTP and stored configuration. Short IDs identify the eight hardcoded definitions:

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

Reject unknown or duplicate IDs. New roles require code and a new stable ID, without per-specialist database columns. The API can expose read-only descriptions/defaults from these definitions; it does not accept specialist behavior or option maps.

Hardcode the AP allowances, restricted non-savable AP pools, abilities, action costs/penalties, and restrictions from [gameplay](../../GAMEPLAY.md#roles-available). This includes medic/rescue extinguishing costs, hazard disposal, remote reveal, commander restrictions, and driver rerolls. Selecting available types, enabling specialists, and the game-wide `gameplay.ap` override remain configurable; individual specialist definitions do not.

The possible exception for general specialist parameters—general AP, restricted non-savable AP counts, and extinguishing/demolition penalties—is deferred. It introduces no per-specialist options, overrides, maps, or placeholder POJOs now. Scope and precedence would need a separate decision if these parameters become configurable.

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
| `config` | `SetupConfig`, converted to versioned UTF-8 JSON bytes |

Project all `core` settings into SQL columns with the same short names; `aiCount` is always configured AI. Also project effective `gameplay.specialists`. Keep `ownerId`, phase, timestamps, version, `humans`, and `available` queryable. There is no current-AI column or duplicate `configuredAi` column. Persist `available` in a numeric SQL column and index `(phase, available)` so player discovery can filter advertised games with `available > 0` directly in SQL, without parsing configuration JSON or calculating availability per row. The JSON is authoritative for editable configuration; human occupancy and lifecycle belong to aggregate columns. Flatten nested POJOs into explicit JDBC columns/converters as needed; the POJO shape does not require database JSON functions or separate tables for every group.

Use a unique nullable `activeOwnerId` and a check that it equals `ownerId` in active phases and is null in terminal phases. Enforce `1 <= H <= P`, `0 <= A`, `H + A <= P`, and the [policy-specific available-slot formula](PRINCIPLES.md#ai-policies). Do not persist occupied/empty totals or duplicate total capacity in a separate occupancy structure. Available humans may exceed physically empty slots because humans can replace AI. Never trust occupancy or computed properties supplied by the client.

Compute current AI as follows; do not materialize it in the summary, configuration JSON, or aggregate columns:

- In the current setup scope, `REPLACE` starts with `A = C`; `STRICT` uses `A = C`; `AUTOFILL` uses `A = P − H` with minimum `C`.
- When deferred membership is implemented, `REPLACE` must derive current AI from actual AI assignments/member state. Configured AI and current human count alone do not determine it after replacements/departures; do not introduce implicit AI replenishment through `min(C, P − H)`.
- Compute occupied slots as `H + A` and empty slots as `P − H − A`. Keep `available` stored using the policy formulas so discovery queries remain efficient.

For each version-checked write, resolve and validate configuration, recalculate affected occupancy/projections including stored `available`, and update JSON, counts, phase, and active ownership in one transaction. Capacity, AI policy/count, and occupancy changes must keep searchable availability consistent. Use additive H2/PostgreSQL-compatible Flyway migrations; bytes map to H2 `BLOB` / PostgreSQL `BYTEA`.

The full persisted document consists of storage metadata and the exact `SetupConfig` above:

```json
{
  "schema": 1,
  "configuration": {
    "core": {
      "name": "Battle with Fire",
      "players": 4,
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
        "difficultyHotSpots": null,
        "firefighterHotSpots": null,
        "reserveHotSpots": null
      },
      "gameplay": {
        "specialists": null,
        "switching": null,
        "treatment": null,
        "escort": null,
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

`schema` versions the JSON encoding; aggregate `version` controls optimistic locking. Setup resolves inherited values against current application defaults; there is no defaults revision field. HTTP concurrency `version`, computed `effective` previews, current AI, runtime beans, strategies, and SQL projections are not serialized into the configuration.

### Later: effective options at game start

When game start is implemented, add server-managed `effectiveOptions` as a persisted snapshot of resolved options. Reuse `RuleOptions`; do not introduce another options POJO. Leave it absent/null before the game starts, and omit it from the current setup JSON examples and implementation scope.

At the successful transition to `running`, resolve the saved overrides against the selected mode/difficulty and current application defaults, validate them, and persist the resolved snapshot atomically with the phase transition. Preserve the editable configuration and its inheritance markers separately. A failed start must not leave a partial snapshot.

Running games use `effectiveOptions` without recalculating it when application defaults change. Retain the snapshot with terminal game history. Treat it as read-only: clients cannot submit or replace it. The optional computed `effective` field during setup remains a preview, not this persisted snapshot. This replaces the earlier defaults revision proposal; hardcoded specialist behavior remains outside configurable options.

### Defaults resources and review points

`GET /games/options/defaults?mode={mode}&level={level}` supplies defaults for a mode, difficulty level, or their combination, using the same short property paths as `RuleOptions`. Final resource payloads and exposure of limits, read-only role descriptions, policies, and validation metadata belong to the API milestone.

Restart saves base defaults and clears rule overrides, restoring all available roles through inheritance while retaining game ID and owner; local reset does the same without saving. Retain the lifecycle and authorization rules above.

The revised proposal combines C’s separation of core/overrides with typed nested groups and catalog metadata. It avoids catalog lookups merely to discover known fields’ Java types; adding a new scalar rule requires a POJO field, catalog metadata, and schema evolution. New specialists require code. Review role-array storage, AP fallback, and proposed specialist constraints before implementation. No API, migration, or gameplay code is changed in this step.

## Setup UI direction

Use [C — Command workspace](mocks/workspace/index.html) for implementation: the existing client shell, local General/Advanced navigation, settings cards, and live capacity summary. Keep [A — Compact panel](mocks/compact/index.html) and [B — Mission briefing](mocks/briefing/index.html) as reference alternatives, accessible through the [comparison index](mocks/index.html).

## Requirements follow-up

The requirements retain their original structure with local corrections. The following topics need new sections or fuller specifications rather than small wording changes; the linked principles remain authoritative:

- **AI capacity:** [policy formulas and occupancy invariants](PRINCIPLES.md#ai-policies) need a dedicated section distinguishing configured AI, current AI, and available human slots.
- **Rules and difficulty:** [mode defaults and override semantics](PRINCIPLES.md#options-and-limits), [preset values](PRINCIPLES.md#difficulty-presets), and [mode strategies](PRINCIPLES.md#strategies) exceed the original optional-switch list.
- **REST and representations:** the original document specifies only abandonment. Documenting all [endpoints, statuses, access rules](PRINCIPLES.md#rest), and [payload fields](PRINCIPLES.md#representations) requires a separate API contract section.
- **Design mocks:** review the [three offline concepts](mocks/index.html) and their [interaction checklist](mocks/README.md), covering AI/difficulty feedback, failure states, and accessibility from the [UI principles](PRINCIPLES.md#ui).

Retention cleanup remains open. Setup-only editing and specialist uniqueness/sufficiency remain proposals; these edits do not resolve them.
