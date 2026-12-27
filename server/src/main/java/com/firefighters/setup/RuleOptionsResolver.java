package com.firefighters.setup;

import com.firefighters.core.DataFieldMessage;
import java.util.List;

/** Resolves and validates effective setup rules and player capacity from saved settings. */
public interface RuleOptionsResolver {
    /**
     * Returns independent mutable effective options without changing the configuration or defaults.
     * Non-null overrides take precedence over difficulty defaults, then mode defaults; false,
     * zero, and empty role lists are explicit values. Unset hot-spot counts are calculated from
     * the selected difficulty and firefighter count. Disabled features retain their counts.
     * A null AP value retains specialist-specific allowances when specialists are enabled;
     * without specialists, an unresolved allowance uses {@code firefighter.gameplay.default-ap}.
     *
     * @param config selected base settings and explicit rule overrides
     * @throws IllegalArgumentException if config, mode, or difficulty is missing, or a hot-spot
     *         default cannot be calculated for the firefighter count
     */
    RuleOptions resolve(GameConfig config);

    /**
     * Calculates counts using the selected policy and {@link GameSettings#humans()}, including the owner.
     * REPLACE and STRICT start with the configured AI count; AUTOFILL fills remaining capacity.
     * REPLACE availability includes replaceable AI; the other policies reserve configured AI slots.
     * Configured maximum capacity validation and post-replacement membership are separate concerns.
     *
     * @throws IllegalArgumentException if settings or policy is missing, capacity is below one,
     *         humans are outside 1..capacity, configured AI is outside 0..capacity-1,
     *         or configured AI cannot fit alongside existing humans
     */
    PlayerCapacity capacity(GameSettings settings);

    /**
     * Returns an immutable list of field violations, empty for valid configuration.
     * Checks selected defaults plus explicit overrides without changing either. Null configuration
     * returns a required violation; independent checks continue when other fields are invalid.
     * Disabled features retain their counts, which must still be nonnegative.
     * Messages use field paths in GameConfig (empty for the configuration itself) and stable
     * codes documented in the setup design; message defaults to code, with no params or locale.
     */
    List<DataFieldMessage> validate(GameConfig config);
}
