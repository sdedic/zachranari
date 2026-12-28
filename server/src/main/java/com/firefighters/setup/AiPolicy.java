package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/** Policy for configured AI and available human slots in setup. */
@Schema(name = "AiPolicy", enumAsRef = true)
public enum AiPolicy {
    /** Humans may replace configured AI. */
    REPLACE,
    /** Configured AI occupies reserved slots. */
    STRICT,
    /** AI fills remaining capacity, with configured AI as the minimum. */
    AUTOFILL
}
