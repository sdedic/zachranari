# M3: Persistence

- Scope: [milestone 3](IMPLEMENTATION-PLAN.md#3-persistence); [design](DESIGN.md#persistence-and-lifecycle).
- Test scope: full data save/read plus key constraints; no exhaustive policy/lifecycle matrix.

1. **Schema (done).** Vendor-specific V7 SQL creates `games`, queryable base columns, capacity/availability checks, checked unique active ownership, and discovery index. Existing migrations stay unchanged. H2 uses BLOB (`BINARY LARGE OBJECT`); PostgreSQL uses BYTEA. Locations: shared `db/migration` plus `db/vendor/{vendor}`. Java V6 rework is tracked in [backlog](../../BACKLOG.md#replace-java-v6-with-vendor-specific-sql).
2. **Mapping (done).** `Game` embeds projected `GameSettings`, stores lifecycle/timestamps and optimistic version, and holds authoritative `GameConfig`. Owner uses the existing account username; account deletion cascades.
3. **Storage (done).** Schema-1 UTF-8 JSON stores `{core, options}` without HTTP version or resolved defaults. Dialect-aware JDBC conversions retain inherited nulls, explicit false/zero/empty roles, and Unicode.
4. **Save consistency (done).** Before-convert callback validates configuration, copies options, rebuilds projections/availability/active-owner key, preserves owner/creation time, and stamps update time. Repository transaction commits the aggregate together.
5. **Focused checks (done).** Two repository tests: every field round-trip/update and queries; uniqueness, stale writes, terminal history, rollback. Existing migration tests cover fresh H2 and upgrades, including H2 PostgreSQL mode. The same two repository tests pass on real PostgreSQL 12 with a fresh schema.

## Verification

- `mvn --batch-mode verify`: 168 tests passed, none skipped; packaged successfully.
- `GamePersistenceIntegrationTest`: both tests also pass with PostgreSQL datasource system-property overrides; verified BYTEA conversion and all field values.
- Fresh/upgrade migration checks pass on H2 and H2 PostgreSQL mode. A real PostgreSQL V6 upgrade was not separately exercised.
- No HTTP changes; exported OpenAPI matches the committed snapshot.

## Engineer notes

- SQL V7 replaces the development Java V7. Existing databases that recorded Java V7 need an explicit history transition; recreate disposable databases or coordinate repair after checking schema equivalence.

- No new M3 decisions needed. Workflow authorization, allowed phase transitions, and HTTP contracts belong to M4–M6.
- Running-game effective-options snapshots remain deferred until game start exists.
- Retention/cleanup and editing scope remain [open questions](DESIGN.md#requirements-follow-up).
