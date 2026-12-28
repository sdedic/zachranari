package com.firefighters.game.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.firefighters.game.GameError;
import com.firefighters.game.GameSummary;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Exposes a safe game error with optional service context through game/setup HTTP advice.
 * @param error flat code, message, and field issues
 * @param data additional context, such as the existing summary on an active-ownership conflict
 */
@Schema(requiredProperties = {"code", "message", "issues"})
public record GameFailureResponse(@JsonUnwrapped GameError error,
                                  @Schema(implementation = GameSummary.class, description = "Existing active game for game.activeOwnership; omitted for other failures.")
                                  @JsonInclude(JsonInclude.Include.NON_NULL) Object data) {}
