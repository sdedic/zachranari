package com.firefighters.game;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.firefighters.setup.GameSettings;

/**
 * Public summary returned by {@link GameService}; base settings serialize as top-level fields.
 * @param id game UUID
 * @param ownerId immutable account username
 * @param phase lifecycle phase
 * @param core shared base settings, flattened in JSON
 * @param available additional permitted humans
 */
public record GameSummary(String id, String ownerId, GamePhase phase,
                          @JsonUnwrapped GameSettings core, int available) {}
