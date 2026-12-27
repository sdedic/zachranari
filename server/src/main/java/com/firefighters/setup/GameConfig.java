package com.firefighters.setup;

/**
 * Full setup configuration with immutable base settings and mutable nullable rule overrides.
 * The record fixes its component references; callers copy options when isolating drafts or snapshots.
 * @param version later HTTP concurrency metadata, not part of configuration storage
 * @param core base settings; null restores application defaults
 * @param options mutable rule overrides; null restores empty inheriting groups
 */
public record GameConfig(Long version, GameSettings core, RuleOptions options) {
    /** Normalizes absent settings and rule groups. */
    public GameConfig {
        core = core == null ? new GameSettings() : core;
        options = options == null ? new RuleOptions() : options;
    }

    /** Creates base defaults with no version or explicit rule overrides. */
    public GameConfig() { this(null, null, null); }
}
