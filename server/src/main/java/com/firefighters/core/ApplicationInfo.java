package com.firefighters.core;

import io.swagger.v3.oas.annotations.media.Schema;

/** Public application metadata returned by GET /public/info. */
public record ApplicationInfo(
    @Schema(description = "Application name", example = "Firefighters") String name,
    @Schema(description = "API availability", example = "ready", allowableValues = {"ready"}) String status,
    @Schema(description = "Application version", example = "1.0.1", pattern = "[0-9.]+") String version
) {}
