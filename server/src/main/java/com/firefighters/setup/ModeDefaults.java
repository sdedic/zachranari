package com.firefighters.setup;

import java.util.Map;

/**
 * Mode strategy and default rules; returned options are independent mutable copies.
 * @param mode rule family
 * @param strategy runtime behavior boundary, never part of stored setup
 * @param defaultDifficulty initial difficulty for this mode
 * @param options nullable defaults resolved by {@link RuleOptionsResolver}
 * @param hotspotCounts default contribution for each supported firefighter count
 */
public record ModeDefaults(GameMode mode, GameModeStrategy strategy, Difficulty defaultDifficulty,
                           RuleOptions options, Map<Integer, Integer> hotspotCounts) {
    /** Captures defaults without retaining mutable caller-owned options or maps. */
    public ModeDefaults {
        options = new RuleOptions(options);
        hotspotCounts = Map.copyOf(hotspotCounts);
    }

    /** Returns an independent mutable options tree suitable for merging. */
    @Override public RuleOptions options() { return new RuleOptions(options); }
}
