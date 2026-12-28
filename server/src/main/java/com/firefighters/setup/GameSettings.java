package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Immutable base settings used by {@link GameConfig} and game summaries.
 * @param name optional game name
 * @param players total human and AI capacity
 * @param humans actual human players including the owner, initially one and maintained by the server
 * @param aiCount configured AI count or minimum, never current occupancy
 * @param aiPolicy AI capacity policy
 * @param firefighters firefighter count, independently of player count
 * @param mode rule family
 * @param difficulty preparation preset
 * @param randomRoles whether specialist roles are assigned randomly
 */
@Schema(requiredProperties = {"players", "humans", "aiCount", "aiPolicy", "firefighters", "mode", "randomRoles"})
public record GameSettings(@Schema(types = {"string", "null"}) String name, int players, int humans, int aiCount, AiPolicy aiPolicy,
                           int firefighters, GameMode mode, @Schema(types = {"string", "null"}) Difficulty difficulty, boolean randomRoles) {
    /** Creates the application base defaults. */
    public GameSettings() {
        this("Battle with Fire", 1, 1, 0, AiPolicy.AUTOFILL, 5, GameMode.FAMILY, Difficulty.FAMILY, true);
    }
}
