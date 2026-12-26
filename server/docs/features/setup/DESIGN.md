# Game setup design notes

## Game setup design

The [setup requirements](REQ-01-GameSetup.md) follow the agreed [principles](PRINCIPLES.md). These describe the target setup architecture; implementation is delivered through the [setup plan](IMPLEMENTATION-PLAN.md).

- Model a game aggregate with UUID, immutable account owner, phase, timestamps, and optimistic version.
- Persist versioned UTF-8 configuration JSON in H2 `BLOB` / PostgreSQL `BYTEA`; project mandatory settings and human/AI occupancy, assigned/empty slots, and available user slots into queryable SQL columns.
- Update JSON, projections, counts, and phase in one transaction. Enforce one active owned game per user through a checked nullable unique active-owner key.
- Keep players, firefighters, and specialist types distinct. Use an extensible specialist catalog and stable-ID arrays over HTTP; avoid per-specialist columns and database JSON-function dependencies.
- Nested typed configuration is a proposed baseline. Flat typed configuration and a typed core with an option catalog remain design alternatives. Specialist storage uses space-delimited IDs for flat/nested models or permanent bit assignments for the catalog alternative.

## Setup defaults and strategies

- Configure mode and difficulty beans through Spring configuration. A mode supplies its strategy, option defaults, and default difficulty; a difficulty supplies option and limit defaults.
- A game-options bean holds nullable overrides, selected defaults, and effective settings. Resolve explicit override → difficulty default → mode default; preserve overrides on mode/difficulty changes and clear them on reset.
- Use `FAMILY`/`REGULAR` modes and separate `BASIC`/`ADVANCED`/`HERO` difficulties. Strategies own rescue, token placement, injury destination, and fire resolution; options hold switches and numeric limits.
- Keep configured AI count separate from current AI occupancy. Apply `REPLACE`, `STRICT`, or `AUTOFILL` calculations from the principles; capacity/policy changes must accommodate existing humans.
- Default AI policy is `AUTOFILL`: current AI fills capacity not occupied by humans, with configured AI as the minimum. With default capacity 1 and the owner occupying one human slot, current AI is 0; with capacity 4, one human, and configured AI 0, current AI is 3 and available user slots are 3.
- Retention cleanup and the proposed setup-only editing/specialist constraints remain open as recorded in the principles.

## Game lifecycle

- Active phases are `setup`, `advertised`, and `running`; terminal phases are `terminated` and `abandoned`.
- Creation persists private setup. Advertisement validates saved setup; retraction returns it to setup.
- Abandonment retains data and atomically releases active ownership. Repeated deletion preserves terminal state, including `terminated`; terminal games cannot reopen.
- Restart saves defaults for an owned setup game while retaining ID and owner. Reset remains local until saved.
- Joining, membership changes, running-game takeover, voting, AI behavior, board initialization, and gameplay are deferred.

## Requirements follow-up

The requirements retain their original structure with local corrections. The following topics need new sections or fuller specifications rather than small wording changes; the linked principles remain authoritative:

- **AI capacity:** [policy formulas and occupancy invariants](PRINCIPLES.md#ai-policies) need a dedicated section distinguishing configured AI, current AI, and available human slots.
- **Rules and difficulty:** [mode defaults and override semantics](PRINCIPLES.md#options-and-limits), [preset values](PRINCIPLES.md#difficulty-presets), and [mode strategies](PRINCIPLES.md#strategies) exceed the original optional-switch list.
- **REST and representations:** the original document specifies only abandonment. Documenting all [endpoints, statuses, access rules](PRINCIPLES.md#rest), and [payload fields](PRINCIPLES.md#representations) requires a separate API contract section.
- **Design mocks:** the original UI sketch does not cover the three offline mock variants, AI/difficulty feedback, failure states, or accessibility checks in the [UI principles](PRINCIPLES.md#ui); these need dedicated acceptance criteria.

Retention cleanup remains open. Setup-only editing and specialist uniqueness/sufficiency remain proposals; these edits do not resolve them.
