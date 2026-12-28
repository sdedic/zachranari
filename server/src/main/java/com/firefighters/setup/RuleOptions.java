package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Mutable rule groups shared by overrides, mode/difficulty defaults, and effective settings.
 * Groups are always present; null leaves inherit. Use a copy before overlaying shared defaults.
 * For example: {@code new RuleOptions(modeOptions).mergeFrom(levelOptions).mergeFrom(userOptions)}.
 */
@Schema(requiredProperties = {"setup", "gameplay"})
public class RuleOptions {
    private SetupOptions setup = new SetupOptions();
    private GameplayOptions gameplay = new GameplayOptions();

    /** Creates empty, inheriting groups. */
    public RuleOptions() {}

    /** Deep-copies both groups and the role list. */
    public RuleOptions(RuleOptions source) {
        setup = new SetupOptions(source.setup);
        gameplay = new GameplayOptions(source.gameplay);
    }

    /** Returns mutable preparation options. */
    public SetupOptions getSetup() { return setup; }

    /** Sets preparation options; null becomes an empty inheriting group. */
    public RuleOptions setSetup(SetupOptions value) {
        setup = value == null ? new SetupOptions() : value;
        return this;
    }

    /** Returns mutable gameplay options. */
    public GameplayOptions getGameplay() { return gameplay; }

    /** Sets gameplay options; null becomes an empty inheriting group. */
    public RuleOptions setGameplay(GameplayOptions value) {
        gameplay = value == null ? new GameplayOptions() : value;
        return this;
    }

    /**
     * Overlays non-null leaves in place and returns this object; null source is ignored.
     * This is a structural merge only: selecting defaults, dynamic counts, and validation are separate.
     */
    public RuleOptions mergeFrom(RuleOptions source) {
        if (source != null) {
            setup.mergeFrom(source.setup);
            gameplay.mergeFrom(source.gameplay);
        }
        return this;
    }
}
