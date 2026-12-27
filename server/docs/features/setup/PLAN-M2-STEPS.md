# M2: Configuration model and validation

Detailed steps for [milestone 2](IMPLEMENTATION-PLAN.md#2-configuration-model-and-validation), following the [principles](PRINCIPLES.md) and [design notes](DESIGN.md).

1. **Settle the remaining model decisions.** Use `AUTOFILL` as the agreed default AI policy. Confirm the nested configuration model and specialist uniqueness/sufficiency rules. Record decisions in the design notes.

2. **Define the typed configuration.** Separate general settings, crew/specialist selection, and nullable rule overrides. Add enums for mode, difficulty, and AI policy, plus an extensible specialist catalog with stable IDs.

3. **Configure defaults and presets.** Supply Family/Regular defaults and Basic/Advanced/Hero presets through Spring configuration. Keep behavior in mode strategies and switches/numeric limits in options; defer gameplay implementation.

4. **Implement effective-setting resolution.** Apply explicit override → difficulty default → mode default. Preserve explicit overrides when mode or difficulty changes; reset clears them. Preserve the distinction between `null` and explicit `false` or zero.

5. **Implement capacity calculations.** Keep configured AI separate from current AI. Calculate occupancy and available human slots for `REPLACE`, `STRICT`, and `AUTOFILL`, validating changes against existing humans.

6. **Implement validation.** Check configurable player limits, AI bounds, firefighter bounds, specialist IDs and sufficiency, numeric limits, and dependencies between enabled options. Distinguish invalid configuration from valid settings whose effects are disabled.

7. **Test the rules and sequences.** Cover defaults, boundary values, every policy and preset, hot-spot brackets, full games, existing humans, inheritance, explicit overrides, mode changes, and reset.

8. **Verify and deliver M2 separately.** Run backend tests, check architecture/coding consistency, and report unresolved decisions. Persistence, REST endpoints, and UI remain in their later milestones.
