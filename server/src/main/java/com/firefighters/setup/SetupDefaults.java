package com.firefighters.setup;

/** Provides configured mode/difficulty defaults and setup bounds. */
public interface SetupDefaults {
    /**
     * Returns the defaults and strategy for a game mode.
     * @throws IllegalArgumentException if mode is null
     */
    ModeDefaults mode(GameMode mode);

    /**
     * Returns a preparation preset usable with either game mode.
     * @throws IllegalArgumentException if difficulty is null
     */
    DifficultyDefaults difficulty(Difficulty difficulty);

    /** Returns supported setup bounds, including the configured player maximum. */
    SetupLimits limits();
}
