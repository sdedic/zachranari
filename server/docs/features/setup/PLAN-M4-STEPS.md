# M4: Create and retrieve API

- Status: steps 1–4 implemented; steps 5–6 remain. Q1–Q4 settled.
- Sources: [milestone 4](IMPLEMENTATION-PLAN.md#4-create-and-retrieve-api), [REST principles](PRINCIPLES.md#rest), [design](DESIGN.md).
- Reuse M2 rules/defaults and M3 persistence. Keep tests focused on new service/HTTP behavior; existing rule matrices stay in M2.

## Endpoint scope

| Endpoint | Result |
| --- | --- |
| `GET /games/options/defaults?mode={mode}&level={level}` | Required `mode`; optional `level` defaults to that mode's configured difficulty. `200`; defaults for the selected combination; no strategy objects |
| `GET /games/options/specialists` | `200`; ID-sorted specialist definitions from `SpecialistCatalog`; independent of selected defaults |
| `POST /games` | Optional `GameSettings` body; empty body uses defaults. `201`; private setup summary; `Location: /games/{id}` |
| `GET /games/current` | `303`; `Location: /games/{id}` for the caller's active game; `404` otherwise; never creates |
| `GET /games/{id}` | `200`; flat summary with base settings, `id`, `ownerId`, `phase`, `available` |
| `GET /games/{id}/setup` | `200`; owner-only setup and current optimistic version; preserve nullable overrides |

- Confirmed authentication required throughout; creation also requires CSRF.
- Owner can read retained games in any phase. Other confirmed users see advertised summaries only; full setup stays private. Membership permissions are deferred.
- Known inaccessible game: `403`; missing game: `404`; duplicate active ownership: `409`; invalid query/input: `400`.
- Listing/discovery, edits, restart, advertise/retract/abandon operations, UI, and gameplay remain M5–M9.

## Implementation steps

1. **Finalize contracts (done).** Apply the recorded decisions below. Define exact defaults, creation, summary, setup, and error schemas. Preserve short names and shared `GameSettings`/`RuleOptions`; do not expose the persistence aggregate wholesale.
   - Check: schema examples match source types; internal projections, active-owner key, storage schema, and strategies are absent.

2. **Add separate public services (done).** `game.GameService` / `game.impl.DefaultGameService` own creation, current lookup, and overviews. `setup.GameSetupService` / `setup.impl.DefaultGameSetupService` own initial configuration preparation, owner-only setup reads, defaults, and specialist metadata. Game creation delegates configuration work through the public setup API. Add public result/error types where the existing types cannot express the HTTP contract. Keep repositories behind the facade.
   - Test: create → current lookup → summary → full setup through the public service; defaults with explicit level and mode-default level; missing mode produces `INVALID_INPUT`; invalid enum query binding/HTTP `400` remains step 5; defaults/reads leave persisted state unchanged.

3. **Implement creation and ownership conflicts (done).** Creation accepts null/default or supplied base settings, initializes one human and empty rule overrides, validates through the setup service, and writes private `SETUP` atomically. The existing-owner precheck is advisory; database uniqueness decides races.
   - The public create workflow suspends any caller transaction and uses a dedicated write transaction. Conflict checks run only after rollback, including on PostgreSQL.
   - Translate Spring's `DuplicateKeyException` in the cause chain only when the attempted UUID is absent and an active game for the owner exists; preserve UUID collisions and unrelated database failures. Return `GameException(CONFLICT, game.activeOwnership)` with the existing active `GameSummary` in `data`, for both the precheck and race paths; HTTP `409` mapping and requester extraction remain step 5.
   - Tests: default/supplied settings and invalid input; a barrier forces both callers past the precheck and yields one persisted game plus one ownership conflict. A missing-account foreign-key failure remains a database error, followed by a successful independent creation.

4. **Implement read representations and authorization (done).** Service read authorization and response projection are in step 2; the configuration-version refactor is complete. Finish remaining read cases here. Build the flat summary from existing base settings/projections; return full overrides only to the owner. `GameSetup` composes `Game.version` and derived `GameConfig`, keeping HTTP JSON `{version, core, options}`. Storage now writes schema-2 options only and reads legacy schema 1; V8 changes only ownership enforcement. Current-game lookup includes setup/advertised/running and excludes terminal history. Use persisted projections for summaries; setup reads do not save or materialize defaults.
   - Test: setup response version equals the persisted row version; configuration/storage contain no version; owner reads, advertised summary visibility, private/terminal isolation, missing/current-absent results, and unchanged row version/JSON after reads. Seed non-setup phases through the repository; lifecycle endpoints remain deferred.

5. **Add REST/security adapters.** Scope existing account persistence-error advice to account controllers so game failures cannot receive account error bodies. Overview/management controllers in `game.rest`; setup/defaults/specialist controllers in `setup.rest`. Shared game failure advice covers both; obtain requester identity from Spring authentication. Return API resource Locations without redirect following in tests. Add `/games` and `/games/**` security matching with confirmed-player access; preserve anonymous preview, pending-account behavior, existing account routes, and CSRF handling. Make malformed JSON/query errors explicit where applicable.
   - Test: one HTTP create/read sequence; compact authorization/error cases for anonymous, pending, nonowner, missing CSRF, unknown game, and duplicate ownership; assert statuses, bodies, Locations, and stored state.

6. **Publish and verify the contract.** Document actionable responses and Location headers; include `/games/**` in springdoc path matching. Export OpenAPI, refresh the committed snapshot, and regenerate client types together. Update `ApplicationIntegrationTest` contract assertions, repository map, and milestone status.
   - Check: backend `mvn --batch-mode verify`; client `npm run generate:api`, `npm run check:api`, and `npm run build`; documentation links/diff consistency. No UI implementation in M4.

## Concrete service and JSON contracts

| Contract | Shape / behavior |
| --- | --- |
| `game.GameService` | `create(ownerId, settings)`, `current(ownerId)`, `summary(requesterId, gameId)`; game overview/lifecycle boundary |
| `setup.GameSetupService` | `initialConfiguration(settings)`, `setup(requesterId, gameId)`, `defaults(mode, difficulty)`, `specialists()`; configuration boundary. Reuses the game aggregate via its DAO contract; repositories remain behind services. |
| Creation input | Null settings uses base defaults. Supplied settings use the `GameSettings` shape; human occupancy becomes 1, null/blank name uses the default, null difficulty uses the selected mode's configured default. A present JSON body's primitive fields remain required by existing record binding. Rule overrides start empty. |
| `GameSummary` | Flat JSON: `id`, `ownerId`, lowercase `phase`, `createdAt`, `updatedAt`, `name`, `players`, `humans`, `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles`, `available`. Shares its fields with `Game` by class inheritance and reuses `GameSettings` with JSON unwrapping. |
| `setup.GameSetup` | Composes `{version, config: GameConfig}` internally; JSON unwrapping preserves `{version, core, options}`. Version comes from the row; options are copied unresolved overrides. |
| Defaults (`GameConfig`) | `{core, options}` for the selected mode/difficulty and initial base settings; options are resolved for that core. Selection IDs remain in `options.setup.roles`; specialist definitions and other metadata are excluded. |
| Specialist metadata (`List<Specialist>`) | Separate call returning immutable, ID-sorted numeric definitions. Client translations use specialist IDs; no selected-role state or runtime strategies. |
| `GameException.data` | Optional `Object` context; active-ownership conflicts carry the existing `GameSummary`. Other current failures leave it null. Future REST advice must preserve this context. |
| `GameError` | `{code, message, issues}`; stable code, safe English fallback, immutable `DataFieldMessage` list (possibly empty). Future advice maps `INVALID_INPUT → 400`, `NOT_FOUND → 404`, `FORBIDDEN → 403`, `CONFLICT → 409`. |

- Service identity arguments must come from a trusted confirmed-authentication adapter; service methods do not authenticate arbitrary username strings. Defaults is pure lookup; HTTP access enforcement is step 5.
- `GameConfig` now has only core/options and is reused for defaults and inside `GameSetup`. Row version stays on `Game`; SQL stores settings once and versioned JSON stores only rule overrides. Existing schema-1 JSON remains readable.
- No REST endpoints, filter-chain changes, or OpenAPI/client generation in steps 1–4. No player records or new transitions.

## Recorded decisions and boundaries

- Q1 settled: creation accepts either an empty body (application defaults) or a body with the `GameSettings` shape (initial base settings). Rule overrides start empty; human occupancy remains server-managed.
- Q2 settled: defaults require `mode`; omitted `level` uses `SetupDefaults.mode(mode).defaultDifficulty()`. Return defaults for that combination, not a catalog or a difficulty-only layer.
- Q3 settled: option 2. `GameConfig` contains only `core` and `options`; a separate setup response composes configuration with `Game.version`. Keep JSON `{version, core, options}` and one concurrency version source.
- Q4 settled: `aiCount` remains the configured AI count/minimum, including the AUTOFILL minimum. Preserve existing capacity validation and SQL constraints. Player records will be created on advertisement; their implementation is deferred and outside M4.

- Keep game overview/management and game setup in separate services, following [feature separation](../../ARCHITECTURE.md#keep-features-separate).
- Owner is the existing immutable account username; authentication supplies it. Clients cannot choose owner or human occupancy.
- Current AI remains computed; never add a persisted/HTTP actual-AI field.
- Specialist metadata uses a separate call; defaults return `GameConfig`, with specialist selection only in `options.setup.roles`.
- Treatment includes escorting; there is no separate escort option.
- SQL migrations use vendor-specific scripts; Java V6 rework stays in [backlog](../../BACKLOG.md#replace-java-v6-with-vendor-specific-sql).
- Running effective-options snapshots, retention cleanup, and membership remain deferred. M4 reads must not introduce transitions or reset existing games.

## Verification

- `mvn --batch-mode verify`: 175 tests passed, none skipped; packaged successfully.
- Focused service/sequence tests cover the create/read sequence, JSON shapes, configured defaults, validation/ownership errors, and read isolation.
- Exported OpenAPI remains byte-for-byte unchanged; no game HTTP endpoints added yet.

- Step 3: all five `GameServiceIntegrationTest` cases also pass on PostgreSQL 12, including the forced creation race and an unrelated foreign-key failure. The temporary server is stopped.

- Shared-model refactor: `Game` inherits timestamped `GameSummary`; V8 makes ownership database-enforced. Populated PostgreSQL V7→V8 upgrade and seven persistence/service tests pass; legacy JSON remains readable and saves as options-only schema 2.

- Step 4: 10 focused game/setup service tests pass on H2. All five retained phases verify current-game eligibility, owner reads, advertised-only public summaries, owner-only setup, persisted versions, one explicit zero override and one unset property, and unchanged row versions/timestamps/JSON bytes after reads. Missing games/current report not found. Existing services already implement these rules; no production changes were needed.

- Test simplification: all 107 game/setup tests pass on H2 after removing repeated property checks and redundant sequence combinations. Full persistence round-trips and distinct validation/authorization cases remain covered.
