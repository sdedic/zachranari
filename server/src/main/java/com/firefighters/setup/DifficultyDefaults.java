package com.firefighters.setup;

/**
 * Preparation defaults applied consistently in either game mode.
 * @param difficulty selected preparation level
 * @param options preset options, returned as independent mutable copies
 * @param hotspotBonus difficulty contribution to the calculated hotspotCount default
 */
public record DifficultyDefaults(Difficulty difficulty, RuleOptions options, int hotspotBonus) {
    /** Captures a deep copy of the supplied preset options. */
    public DifficultyDefaults { options = new RuleOptions(options); }

    /** Returns an independent mutable options tree suitable for merging with mode defaults. */
    @Override public RuleOptions options() { return new RuleOptions(options); }
}
