package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/** Rule family selected by setup; behavior belongs to its mode strategy. */
@Schema(name = "GameMode", enumAsRef = true)
public enum GameMode {
    /** Baseline family rules. */
    FAMILY,
    /** Regular rules with advanced features enabled by default. */
    REGULAR
}
