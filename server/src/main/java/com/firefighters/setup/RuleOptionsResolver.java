package com.firefighters.setup;

/** Resolves saved rule overrides against the selected mode and difficulty defaults. */
public interface RuleOptionsResolver {
    /**
     * Returns independent mutable effective options without changing the configuration or defaults.
     * Non-null overrides take precedence over difficulty defaults, then mode defaults; false,
     * zero, and empty role lists are explicit values. Unset hot-spot counts are calculated from
     * the selected difficulty and firefighter count. Disabled features retain their counts.
     * A null AP value retains specialist-specific allowances when specialists are enabled;
     * without specialists, an unresolved allowance uses {@code firefighter.gameplay.default-ap}.
     *
     * @param config selected base settings and explicit rule overrides
     * @throws IllegalArgumentException if config, mode, or difficulty is missing, or a hot-spot
     *         default cannot be calculated for the firefighter count
     */
    RuleOptions resolve(GameConfig config);
}
