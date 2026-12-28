package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/** Preparation preset selected independently of the mode's gameplay rules. */
@Schema(name = "Difficulty", enumAsRef = true)
public enum Difficulty {
    /** Gentle preparation with no initial explosions, hazards, or hot spots. */
    FAMILY,
    /** Basic preparation. */
    BASIC,
    /** Middle preparation difficulty. */
    ADVANCED,
    /** Most demanding preparation. */
    HERO
}
