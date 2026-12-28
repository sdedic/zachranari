# Game setup implementation plan

- Follow [principles](PRINCIPLES.md) and reconcile [requirements](REQ-01-GameSetup.md).
- Deliver each milestone as a separate reviewable change.

## 1. Finalize setup contracts and design examples

- Update `REQ-01-GameSetup.md` and `ARCHITECTURE.md` to match `PRINCIPLES.md`: settings, `/games` endpoints, and lifecycle.
- Document Family/Basic/Advanced/Hero presets in `GAMEPLAY.md`; record the chosen default AI policy in `DESIGN.md`.
- Describe the full configuration with shared base/summary settings, nested POJOs, short names, JSON, specialist storage, and tradeoffs.
- Create three offline HTML mocks plus an index, covering General/Advanced tabs, existing-game choices, advertised summary, and errors.
- Check examples against requirements; verify mock links, mobile layout, labels, and keyboard focus.

## 2. Configuration model and validation

- Status: complete; [M2 steps and verification](PLAN-M2-STEPS.md).

- Implement typed setup, defaults, enums, and specialist catalog.
- Implement nullable rule overrides and difficulty presets.
- Implement `REPLACE`, `STRICT`, and `AUTOFILL` capacity calculations.
- Test defaults, configured player maximum, AI bounds, firefighter bounds, and specialist sufficiency.
- Test current AI, replacement capacity, autofill minimum, full games, and existing-human constraints.
- Test all presets, hot-spot brackets, disabled effects, inheritance, explicit false, mode changes, reset, and invalid IDs/enums.

## 3. Persistence

- Status: implemented; [M3 delivery notes](PLAN-M3-STEPS.md). Focused tests cover full data round-trips and key persistence constraints.

- Add Flyway migrations, JDBC mappings, JSON conversion, SQL projections, and count invariants.
- Enforce one active owned game and optimistic locking.
- Test H2/PostgreSQL fresh and upgrade migrations.
- Test settings round-trips, queryable fields/counts, terminal history, rollback, stale writes, and concurrent ownership.

## 4. Create and retrieve API

- Status: complete; [M4 steps, agreed contracts, and verification](PLAN-M4-STEPS.md), [API guide](API.md). Q1–Q4 settled.

- Implement setup options, creation, current-game redirect, summary, and full setup.
- Add separate public game-management and setup services, REST controllers/advice, security, and OpenAPI contracts.
- Test `201` creation, `303` Location without redirect following, absent-current `404`, and side-effect-free reads.
- Test representation shapes, ownership, authentication, CSRF, unknown games, and concurrent creation.
- Cover service operations, HTTP success/errors, and create/retrieve sequences.

## 5. Edit setup API

- Implement versioned `PUT /games/{id}/setup`.
- Reconcile draft AI occupancy and projections transactionally.
- Support reset/restart by saving defaults; retain owner and game ID.
- Test all settings/policies, save/reload, stale writes, invalid input, unauthorized writes, and setup-only editing.
- Verify rejected updates preserve configuration, counts, and projections.

## 6. Advertise, retract, and abandon

- Filtered, sortable, pageable `GET /games` delivered separately; lifecycle writes remain pending.

- Implement advertisement `PUT`/`DELETE`, game `DELETE`, and filtered game listing.
- Retain abandoned records; release active ownership atomically.
- Preserve the existing anonymous preview boundary.
- Test visibility, idempotency, `204` responses, ownership, and invalid-transition `409`.
- Test terminal-state preservation, authorized retrieval, concurrent transitions, and abandon-then-create.

## 7. General setup UI

- Add protected routes and reusable phase/tab shell.
- Add create/continue/restart, General fields, AI policy/count, difficulty, and capacity summary.
- Add save, busy/error states, and validation feedback.
- Test defaults, redirect-to-page navigation, policy limits, save/reload, expired sessions, and network failures.
- Check duplicate-submit protection, mobile layout, and keyboard access.

## 8. Advanced setup UI

- Add specialist selection, rule overrides, effective defaults, reset, and unsaved-change handling.
- Test specialist sufficiency, override preservation, disabled effects, and reset-versus-restart behavior.
- Check tabs, focus, error association, and narrow screens.

## 9. Advertised overview and integration

- Add advertised/terminal summaries and advertise/retract/abandon controls.
- Refresh OpenAPI snapshot and generated TypeScript together.
- Verify create → edit → save → reload → continue → advertise → list → retract → edit → advertise → abandon → create.
- Verify current AI and available user slots throughout.
- Run backend `mvn verify`.
- Run client `npm test`, `npm run build`, and `npm run check:api`.
- Confirm PostgreSQL coverage and architecture/coding/repository consistency.
- Report unverified environment-dependent checks.

## Boundaries

- UI implementation may start after its API contracts stabilize.
- Defer actual membership, AI replacement on joining, departures, running takeover, voting, AI behavior, board initialization, and gameplay. Future player-record creation happens on advertisement; it is outside M4.
- With future game start, persist a read-only `effectiveOptions` snapshot of resolved options atomically with entering `running`; reuse `RuleOptions` and retain the snapshot for game history.
- Reserve `/games/{id}/members`; defer its verbs and payloads.
- Defer physical cleanup until retention requirements are chosen.
