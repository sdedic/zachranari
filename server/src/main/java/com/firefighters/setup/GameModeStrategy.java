package com.firefighters.setup;

/** Mode behavior boundary referenced by defaults; gameplay operations are deferred. */
public interface GameModeStrategy {
    /** Returns the rule family implemented by this strategy. */
    GameMode mode();
}
