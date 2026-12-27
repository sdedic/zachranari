# M2: Configuration model and validation

Detailed steps for [milestone 2](IMPLEMENTATION-PLAN.md#2-configuration-model-and-validation), following the [principles](PRINCIPLES.md) and [design notes](DESIGN.md).

Steps 1–4 are implemented. The mutable option POJOs support deep copying and null-aware overlays; `SetupDefaults` returns configuration-backed definitions with independent option copies. Public `RuleOptionsResolver.resolve(GameConfig)` merges mode, difficulty, and explicit overrides, then resolves contextual hot spots and AP. Tests cover precedence, settings changes, reset, disabled features, and result isolation. Capacity calculations, validation, and their sequence tests remain in steps 5–8. See the [M2 decisions](DESIGN.md#m2-steps-14-decisions-and-implementation).

1. **Settle the remaining model decisions.** Use `AUTOFILL` as the agreed default AI policy. Confirm the nested configuration model and specialist uniqueness/sufficiency rules. Record decisions in the design notes.

2. **Define the typed configuration.** Separate general settings, crew/specialist selection, and nullable rule overrides. Add enums for mode, difficulty, and AI policy, plus an extensible specialist catalog with stable IDs.

3. **Configure defaults and presets.** Bind Family/Regular mode defaults and Family/Basic/Advanced/Hero difficulty presets from application configuration, and expose them through `SetupDefaults.mode(GameMode)` and `SetupDefaults.difficulty(Difficulty)` instead of maps or individual preset beans. Keep behavior in mode strategies and switches/numeric limits in options; defer gameplay implementation.

4. **Implement effective-setting resolution (done).** `RuleOptionsResolver`, implemented by `impl.SetupOptionResolver`, applies explicit override → difficulty default → mode default in either mode and returns a fresh mutable tree. Family mode defaults to Family difficulty, and Regular mode to Basic. Settings changes recompute inherited values while keeping explicit overrides; reset supplies empty overrides. Preserve `null` versus explicit `false`, zero, or empty roles, and retain counts for disabled features. Calculate unset hot spots from difficulty plus firefighter contributions; retain null AP for specialists or use `firefighter.gameplay.default-ap` (shipped as 4) without specialists when AP remains unset.

5. **Implement capacity calculations.** Keep configured AI separate from current AI. Calculate occupancy and available human slots for `REPLACE`, `STRICT`, and `AUTOFILL`, validating changes against existing humans.

6. **Implement validation.** Check configurable player limits, AI bounds, firefighter bounds, specialist IDs and sufficiency, numeric limits, and dependencies between enabled options. Distinguish invalid configuration from valid settings whose effects are disabled.

7. **Test the rules and sequences.** Cover defaults, boundary values, every policy and preset, hot-spot brackets, full games, existing humans, inheritance, explicit overrides, mode changes, and reset.

8. **Verify and deliver M2 separately.** Run backend tests, check architecture/coding consistency, and report unresolved decisions. Persistence, REST endpoints, and UI remain in their later milestones.
