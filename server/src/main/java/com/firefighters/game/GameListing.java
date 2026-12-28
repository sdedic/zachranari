package com.firefighters.game;

import java.util.List;

/**
 * Bounded visible summaries and their matching total, returned by {@link GameService#list}.
 * @param content summaries selected from the requested offset
 * @param totalElements total visible games matching the filters, before limiting results
 */
public record GameListing(List<GameSummary> content, long totalElements) {
    /** Copies summary content to keep the result immutable. */
    public GameListing { content = List.copyOf(content); }
}
