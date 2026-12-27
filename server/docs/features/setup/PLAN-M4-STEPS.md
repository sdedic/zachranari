# M4: Create and retrieve API

- Status: planned; Q1–Q4 settled, ready for implementation.
- Sources: [milestone 4](IMPLEMENTATION-PLAN.md#4-create-and-retrieve-api), [REST principles](PRINCIPLES.md#rest), [design](DESIGN.md).
- Reuse M2 rules/defaults and M3 persistence. Keep tests focused on new service/HTTP behavior; existing rule matrices stay in M2.

## Endpoint scope

| Endpoint | Result |
| --- | --- |
| `GET /games/options/defaults?mode={mode}&level={level}` | Required `mode`; optional `level` defaults to that mode's configured difficulty. `200`; defaults for the selected combination; no strategy objects |
| `POST /games` | Optional `GameSettings` body; empty body uses defaults. `201`; private setup summary; `Location: /games/{id}` |
| `GET /games/current` | `303`; `Location: /games/{id}` for the caller's active game; `404` otherwise; never creates |
| `GET /games/{id}` | `200`; flat summary with base settings, `id`, `ownerId`, `phase`, `available` |
| `GET /games/{id}/setup` | `200`; owner-only setup and current optimistic version; preserve nullable overrides |

- Confirmed authentication required throughout; creation also requires CSRF.
- Owner can read retained games in any phase. Other confirmed users see advertised summaries only; full setup stays private. Membership permissions are deferred.
- Known inaccessible game: `403`; missing game: `404`; duplicate active ownership: `409`; invalid query/input: `400`.
- Listing/discovery, edits, restart, advertise/retract/abandon operations, UI, and gameplay remain M5–M9.

## Implementation steps

1. **Finalize contracts.** Apply the recorded decisions below. Define exact defaults, creation, summary, setup, and error schemas. Preserve short names and shared `GameSettings`/`RuleOptions`; do not expose the persistence aggregate wholesale.
   - Check: schema examples match source types; internal projections, active-owner key, storage schema, and strategies are absent.

2. **Add the public game facade.** Introduce `game.GameManagement` with one implementation in `game.impl` for creation, current-game lookup, authorized reads, and defaults retrieval through public setup APIs. Add public result/error types where the existing types cannot express the HTTP contract. Keep repositories behind the facade.
   - Test: create → current lookup → summary → full setup through the public service; defaults with explicit level and mode-default level; missing/invalid mode or invalid level returns `400`; defaults/reads leave persisted state unchanged.

3. **Implement creation and ownership conflicts.** Derive owner from authentication and initial humans from server state (`1`); accept an empty body for default settings or a `GameSettings` body for initial base settings. Validate supplied settings and persist private `SETUP` with empty inheriting rule overrides; creation does not accept `GameConfig`/rule overrides. Keep the write transactional; retain database uniqueness as the race arbiter. Translate only the active-owner uniqueness conflict to `409`, after the failed transaction has rolled back; unrelated database errors remain failures.
   - Test: empty-body defaults and supplied `GameSettings` round-trip; invalid settings return `400`; persisted identity/configuration/projections; second creation conflicts; one two-request race produces exactly one game and one ownership conflict.

4. **Implement read representations and authorization.** Build the flat summary from existing base settings/projections; return full overrides only to the owner. Remove `version` from `GameConfig`; compose a versioned setup response from `Game.version` and the configuration, keeping top-level JSON `{version, core, options}`. Update configuration constructors, codec/callback usages, and tests; stored JSON stays `{core, options}` with no schema migration. Current-game lookup includes setup/advertised/running and excludes terminal history. Use persisted projections for summaries; setup reads do not save or materialize defaults.
   - Test: setup response version equals the persisted row version; configuration/storage contain no version; owner reads, advertised summary visibility, private/terminal isolation, missing/current-absent results, and unchanged row version/JSON after reads. Seed non-setup phases through the repository; lifecycle endpoints remain deferred.

5. **Add REST/security adapters.** Controllers/advice in `game.rest`; obtain requester identity from Spring authentication. Return API resource Locations without redirect following in tests. Add `/games` and `/games/**` security matching with confirmed-player access; preserve anonymous preview, pending-account behavior, existing account routes, and CSRF handling. Make malformed JSON/query errors explicit where applicable.
   - Test: one HTTP create/read sequence; compact authorization/error cases for anonymous, pending, nonowner, missing CSRF, unknown game, and duplicate ownership; assert statuses, bodies, Locations, and stored state.

6. **Publish and verify the contract.** Document actionable responses and Location headers; include `/games/**` in springdoc path matching. Export OpenAPI, refresh the committed snapshot, and regenerate client types together. Update `ApplicationIntegrationTest` contract assertions, repository map, and milestone status.
   - Check: backend `mvn --batch-mode verify`; client `npm run generate:api`, `npm run check:api`, and `npm run build`; documentation links/diff consistency. No UI implementation in M4.

## Recorded decisions and boundaries

- Q1 settled: creation accepts either an empty body (application defaults) or a body with the `GameSettings` shape (initial base settings). Rule overrides start empty; human occupancy remains server-managed.
- Q2 settled: defaults require `mode`; omitted `level` uses `SetupDefaults.mode(mode).defaultDifficulty()`. Return defaults for that combination, not a catalog or a difficulty-only layer.
- Q3 settled: option 2. `GameConfig` contains only `core` and `options`; a separate setup response composes configuration with `Game.version`. Keep JSON `{version, core, options}` and one concurrency version source.
- Q4 settled: `aiCount` remains the configured AI count/minimum, including the AUTOFILL minimum. Preserve existing capacity validation and SQL constraints. Player records will be created on advertisement; their implementation is deferred and outside M4.

- Owner is the existing immutable account username; authentication supplies it. Clients cannot choose owner or human occupancy.
- Current AI remains computed; never add a persisted/HTTP actual-AI field.
- Treatment includes escorting; there is no separate escort option.
- SQL migrations use vendor-specific scripts; Java V6 rework stays in [backlog](../../BACKLOG.md#replace-java-v6-with-vendor-specific-sql).
- Running effective-options snapshots, retention cleanup, and membership remain deferred. M4 reads must not introduce transitions or reset existing games.
