package com.firefighters.setup;

/** Policy for configured AI and available human slots in setup. */
public enum AiPolicy {
    /** Humans may replace configured AI. */
    REPLACE,
    /** Configured AI occupies reserved slots. */
    STRICT,
    /** AI fills remaining capacity, with configured AI as the minimum. */
    AUTOFILL
}
