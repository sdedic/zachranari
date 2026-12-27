package com.firefighters.setup.impl;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.DifficultyDefaults;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.ModeDefaults;
import com.firefighters.setup.PlayerCapacity;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.SetupOptions;
import com.firefighters.setup.SpecialistCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Resolves and validates rules and player capacity from configured defaults and saved settings. */
@Service
public class SetupOptionResolver implements RuleOptionsResolver {
    private final SetupDefaults defaults;
    private final SpecialistCatalog specialists;
    private final int defaultAp;

    /** Uses configured setup defaults and the AP fallback for non-specialists. */
    public SetupOptionResolver(SetupDefaults defaults, SpecialistCatalog specialists,
                               @Value("${firefighter.gameplay.default-ap}") int defaultAp) {
        this.defaults = defaults;
        this.specialists = specialists;
        this.defaultAp = defaultAp;
    }

    @Override public RuleOptions resolve(GameConfig config) {
        if (config == null) throw new IllegalArgumentException("Game configuration is required");
        var settings = config.core();
        var mode = defaults.mode(settings.mode());
        var difficulty = defaults.difficulty(settings.difficulty());
        var effective = mergeOptions(mode, difficulty, config.options());
        if (effective.getSetup().getHotspotCount() == null) {
            effective.getSetup().setHotspotCount(hotspotContribution(mode, difficulty, settings.firefighters()));
        }
        return effective;
    }

    @Override public PlayerCapacity capacity(GameSettings settings) {
        if (settings == null) throw new IllegalArgumentException("Game settings are required");
        if (settings.aiPolicy() == null) throw new IllegalArgumentException("AI policy is required");
        int capacity = settings.players();
        int humans = settings.humans();
        int configuredAi = settings.aiCount();
        if (capacity < 1) throw new IllegalArgumentException("Player capacity must be at least one");
        if (humans < 1 || humans > capacity) {
            throw new IllegalArgumentException("Human count must be between one and player capacity");
        }
        if (configuredAi < 0 || configuredAi >= capacity) {
            throw new IllegalArgumentException("Configured AI count must be between zero and player capacity minus one");
        }
        int free = capacity - humans;
        if (configuredAi > free) {
            throw new IllegalArgumentException("Configured AI cannot fit alongside existing humans");
        }
        int currentAi = configuredAi;
        if (settings.aiPolicy() == AiPolicy.AUTOFILL) currentAi = free;
        int available = free;
        if (settings.aiPolicy() != AiPolicy.REPLACE) available -= configuredAi;
        return new PlayerCapacity(currentAi, humans + currentAi, free - currentAi, available);
    }

    @Override public List<DataFieldMessage> validate(GameConfig config) {
        if (config == null) return List.of(new DataFieldMessage("required", ""));
        var violations = new ArrayList<DataFieldMessage>();
        var settings = config.core();
        var limits = defaults.limits();
        if (settings.mode() == null) violations.add(new DataFieldMessage("required", "core.mode"));
        if (settings.difficulty() == null) violations.add(new DataFieldMessage("required", "core.difficulty"));
        if (settings.aiPolicy() == null) violations.add(new DataFieldMessage("required", "core.aiPolicy"));

        int players = settings.players();
        int humans = settings.humans();
        int ai = settings.aiCount();
        if (players < 1 || players > limits.maxPlayers()) {
            violations.add(new DataFieldMessage("outOfRange", "core.players"));
        }
        boolean validHumans = humans >= 1 && (players < 1 || humans <= players);
        if (!validHumans) violations.add(new DataFieldMessage("outOfRange", "core.humans"));
        boolean validAi = ai >= 0 && (players < 1 || ai < players);
        if (!validAi) violations.add(new DataFieldMessage("outOfRange", "core.aiCount"));
        if (players >= 1 && validHumans && validAi && settings.aiPolicy() != null) {
            try {
                capacity(settings);
            } catch (IllegalArgumentException ex) {
                violations.add(new DataFieldMessage("insufficientCapacity", "core.aiCount"));
            }
        }
        boolean validFirefighters = settings.firefighters() >= limits.minFirefighters()
            && settings.firefighters() <= limits.maxFirefighters();
        if (!validFirefighters) {
            violations.add(new DataFieldMessage("outOfRange", "core.firefighters"));
        } else if (settings.firefighters() < players) {
            violations.add(new DataFieldMessage("belowPlayerCapacity", "core.firefighters"));
        }

        var mode = settings.mode() == null ? null : defaults.mode(settings.mode());
        var difficulty = settings.difficulty() == null ? null : defaults.difficulty(settings.difficulty());
        var effective = mergeOptions(mode, difficulty, config.options());
        var setup = effective.getSetup();
        var gameplay = effective.getGameplay();
        nonnegative(violations, "options.setup.hazardCount", setup.getHazardCount());
        nonnegative(violations, "options.setup.explosions", setup.getExplosions());
        nonnegative(violations, "options.setup.hotspotCount", setup.getHotspotCount());
        nonnegative(violations, "options.setup.reserveHotSpots", setup.getReserveHotSpots());
        nonnegative(violations, "options.gameplay.ap", gameplay.getAp());

        var known = new HashSet<String>();
        for (var specialist : specialists.all()) known.add(specialist.id());
        var seen = new HashSet<String>();
        var available = new HashSet<String>();
        if (setup.getRoles() != null) {
            for (int i = 0; i < setup.getRoles().size(); i++) {
                String role = setup.getRoles().get(i);
                String path = "options.setup.roles[" + i + "]";
                if (!known.contains(role)) violations.add(new DataFieldMessage("unknownSpecialist", path));
                else available.add(role);
                if (!seen.add(role)) violations.add(new DataFieldMessage("duplicateSpecialist", path));
            }
        }
        boolean enabledSpecialists = Boolean.TRUE.equals(gameplay.getSpecialists());
        if (enabledSpecialists && validFirefighters && available.size() < settings.firefighters()) {
            violations.add(new DataFieldMessage("insufficientSpecialists", "options.setup.roles"));
        }
        if (!Boolean.TRUE.equals(gameplay.getVehicles())) {
            if (Boolean.TRUE.equals(gameplay.getCannon())) {
                violations.add(new DataFieldMessage("requiresVehicles", "options.gameplay.cannon"));
            }
            if (Boolean.TRUE.equals(gameplay.getTransport())) {
                violations.add(new DataFieldMessage("requiresVehicles", "options.gameplay.transport"));
            }
        }
        if (Boolean.TRUE.equals(gameplay.getTreatment()) && (!enabledSpecialists || !available.contains("medic"))) {
            violations.add(new DataFieldMessage("requiresMedic", "options.gameplay.treatment"));
        }
        return List.copyOf(violations);
    }

    private RuleOptions mergeOptions(ModeDefaults mode, DifficultyDefaults difficulty, RuleOptions overrides) {
        var effective = mode == null ? new RuleOptions() : mode.options();
        if (difficulty != null) effective.mergeFrom(difficulty.options());
        effective.mergeFrom(overrides);
        var gameplay = effective.getGameplay();
        if (gameplay.getAp() == null && Boolean.FALSE.equals(gameplay.getSpecialists())) gameplay.setAp(defaultAp);
        return effective;
    }

    private static void nonnegative(List<DataFieldMessage> violations, String path, Integer value) {
        if (value != null && value < 0) violations.add(new DataFieldMessage("negative", path));
    }

    /**
     * Returns an explicit hotspotCount, or the mode/difficulty/firefighter default.
     * Explosion markers and reserve markers are separate from this count. Disabling hot spots
     * suppresses preparation effects later, without changing this value or the saved override.
     *
     * @param settings selected mode, difficulty, and firefighter count
     * @param overrides raw user overrides, before merging defaults; null means none
     * @throws IllegalArgumentException if the mode or required difficulty is missing, or the firefighter count is unsupported
     */
    public int hotspotCount(GameSettings settings, SetupOptions overrides) {
        if (overrides != null && overrides.getHotspotCount() != null) return overrides.getHotspotCount();
        var mode = defaults.mode(settings.mode());
        var difficulty = defaults.difficulty(settings.difficulty());
        var fixed = difficulty.options().getSetup().getHotspotCount();
        if (fixed != null) return fixed;
        fixed = mode.options().getSetup().getHotspotCount();
        if (fixed != null) return fixed;
        return hotspotContribution(mode, difficulty, settings.firefighters());
    }

    private static int hotspotContribution(ModeDefaults mode, DifficultyDefaults difficulty, int firefighters) {
        var contribution = mode.hotspotCounts().get(firefighters);
        if (contribution == null) {
            throw new IllegalArgumentException("Unsupported firefighter count: " + firefighters);
        }
        return contribution + difficulty.hotspotBonus();
    }
}
