package com.firefighters.game.rest;

import com.firefighters.game.GameListing;
import com.firefighters.game.GameSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Stable paged response for GET /games, containing summary projections and matching totals.
 * @param content summaries on this page
 * @param offset zero-based index of the first requested result
 * @param size requested page size
 * @param totalElements number of visible, filtered games
 */
@Schema(requiredProperties = {"content", "offset", "size", "totalElements"})
public record GamePage(List<GameSummary> content, long offset, int size, long totalElements) {
    /** Copies content to keep the response immutable. */
    public GamePage { content = List.copyOf(content); }

    /** Combines the service result with the requested offset and limit. */
    public GamePage(GameListing result, long offset, int size) {
        this(result.content(), offset, size, result.totalElements());
    }
}
