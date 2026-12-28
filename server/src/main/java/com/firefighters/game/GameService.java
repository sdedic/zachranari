package com.firefighters.game;

import com.firefighters.setup.GameSettings;

/**
 * Manages game creation, current-game lookup, and authorized overview access.
 * Callers supply a trusted, confirmed account identity; HTTP authentication/CSRF belong to adapters.
 */
public interface GameService {
    /**
     * Creates private setup with one human and empty rule overrides; null settings use defaults.
     * Null/blank name uses the default name; omitted difficulty uses the selected mode's default.
     * Supplied human occupancy is replaced by the server's initial count of one.
     * Commits creation in its own transaction, suspending any caller transaction, so a failed insert
     * is rolled back before an active-owner conflict is checked and reported.
     * An ownership conflict supplies the existing {@link GameSummary} through {@link GameException#data()}.
     * @throws GameException for invalid input or an already active owned game
     * @throws org.springframework.dao.DataAccessException for persistence failures
     */
    GameSummary create(String ownerId, GameSettings settings);

    /**
     * Returns the owner's active summary without creating or changing a game.
     * @throws GameException if owner identity is absent or no active game exists
     */
    GameSummary current(String ownerId);

    /**
     * Returns an owned game's summary in any phase, or an advertised summary for another user.
     * @throws GameException for absent requester, missing game, or insufficient access
     */
    GameSummary summary(String requesterId, String gameId);

}
