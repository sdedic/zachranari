package com.firefighters.setup;

import com.firefighters.game.GameException;
import java.util.List;

/** Prepares and retrieves game configuration separately from game overview and lifecycle management. */
public interface GameSetupService {
    /**
     * Prepares validated initial settings with one human and empty rule overrides, without saving.
     * Null settings use defaults; null/blank name and absent difficulty use configured defaults.
     * @throws GameException if the normalized settings are invalid
     */
    GameConfig initialConfiguration(GameSettings settings);

    /**
     * Returns copied overrides and the aggregate version; owners can read any retained phase.
     * Confirmed nonowners can read advertised, running, terminated, and abandoned games.
     * The caller supplies a trusted confirmed account identity; HTTP authentication belongs to adapters.
     * @throws GameException for absent requester, missing game, or nonowner access to private setup
     */
    GameSetup setup(String requesterId, String gameId);

    /**
     * Returns resolved defaults for required mode and optional difficulty, without database writes.
     * Null difficulty uses the mode's configured default; contextual values use initial base settings.
     * @throws GameException if mode is absent
     */
    GameConfig defaults(GameMode mode, Difficulty difficulty);

    /** Returns the read-only, ID-sorted specialist definitions independently of game defaults. */
    List<Specialist> specialists();
}
