package com.firefighters.game;

import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;

/**
 * Optional, conjunctive filters for {@link GameService#list}; visibility is always enforced separately.
 * @param phase exact lifecycle phase, or null for all visible phases
 * @param ownerId exact owner username, or null for any visible owner
 * @param mode exact rule family, or null for either
 * @param difficulty exact preparation preset, or null for any
 * @param name case-insensitive literal name substring, or null/empty for any name
 * @param minAvailable inclusive minimum additional human places, or null for any capacity
 */
public record GameFilter(GamePhase phase, String ownerId, GameMode mode, Difficulty difficulty,
                         String name, Integer minAvailable) {}
