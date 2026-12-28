package com.firefighters.setup;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Authorized configuration response from {@link GameSetupService}, composing configuration with its aggregate version.
 * JSON remains flat: version, core, options.
 * @param version aggregate row version, the single concurrency source
 * @param config configuration copied for independent mutable overrides; null leaves retain inheritance
 */
@Schema(requiredProperties = {"version", "core", "options"})
public record GameSetup(long version, @JsonUnwrapped GameConfig config) {
    /** Copies mutable options without materializing defaults. */
    public GameSetup { config = new GameConfig(config.core(), new RuleOptions(config.options())); }
}
