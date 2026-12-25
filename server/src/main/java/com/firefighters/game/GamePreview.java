package com.firefighters.game;

/** Public game summary returned by GET /public/games/preview. */
public record GamePreview(String id, String title, String description) {}
