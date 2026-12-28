package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Full setup configuration with immutable base settings and mutable nullable rule overrides.
 * The record fixes its component references; callers copy options when isolating drafts or snapshots.
 * @param core base settings; null restores application defaults
 * @param options mutable rule overrides; null restores empty inheriting groups
 */
@Schema(requiredProperties = {"core", "options"})
public record GameConfig(GameSettings core, RuleOptions options) {
    /** Normalizes absent settings and rule groups. */
    public GameConfig {
        core = core == null ? new GameSettings() : core;
        options = options == null ? new RuleOptions() : options;
    }

    /** Creates base defaults with no explicit rule overrides. */
    public GameConfig() { this(null, null); }
}
