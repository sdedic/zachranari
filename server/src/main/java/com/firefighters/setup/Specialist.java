package com.firefighters.setup;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Immutable, language-independent specialist metadata supplied by {@link SpecialistCatalog}.
 * Specialist code determines eligible bonus-AP uses and implements exceptional behavior.
 * @param id stable short ID used in role selection and client translations
 * @param generalAp general-purpose AP allowance per turn
 * @param bonusAp additional non-savable AP, interpreted by the specialist strategy
 * @param extinguishingMultiplier positive multiplier for ordinary extinguishing, excluding the cannon
 * @param demolitionAp demolition cost override; null inherits the standard action cost
 * @param cannonAp water-cannon cost override; null inherits the standard action cost
 */
public record Specialist(String id, int generalAp, int bonusAp, int extinguishingMultiplier,
                         @Schema(types = {"integer", "null"}) Integer demolitionAp,
                         @Schema(types = {"integer", "null"}) Integer cannonAp) {
    /**
     * Validates the specialist identity and numeric metadata.
     * @throws IllegalArgumentException if the ID is invalid, general AP/multiplier is not positive,
     *         or bonus AP or a supplied cost is negative
     */
    public Specialist {
        if (id == null || !id.matches("[a-z][a-z0-9-]*") || generalAp < 1 || bonusAp < 0
                || extinguishingMultiplier < 1 || demolitionAp != null && demolitionAp < 0
                || cannonAp != null && cannonAp < 0) {
            throw new IllegalArgumentException("Invalid specialist metadata: " + id);
        }
    }
}
