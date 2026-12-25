package com.firefighters.game;

/**
 * Public game summary returned by GET /public/games/preview.
 *
 * @param id game identifier
 * @param title public display title
 * @param description public teaser text
 */
public record GamePreview(String id, String title, String description) {}
