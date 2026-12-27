package com.firefighters.setup.spring;

import com.firefighters.setup.Difficulty;
import com.firefighters.setup.DifficultyDefaults;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameModeStrategy;
import com.firefighters.setup.ModeDefaults;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.SetupLimits;
import com.firefighters.setup.Specialist;
import com.firefighters.setup.SpecialistCatalog;
import com.firefighters.setup.impl.FamilyModeStrategy;
import com.firefighters.setup.impl.RegularModeStrategy;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires bound configuration and runtime strategies into setup-default and specialist-catalog beans. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SetupConfiguration.SetupProperties.class, SetupConfiguration.SpecialistProperties.class})
public class SetupConfiguration {
    /** Creates the defaults lookup service from configuration and mode strategies. */
    @Bean
    SetupDefaults setupDefaults(SetupProperties properties) {
        return new ConfiguredSetupDefaults(properties,
            List.of(new FamilyModeStrategy(), new RegularModeStrategy()));
    }

    /** Creates the validated specialist lookup service. */
    @Bean
    SpecialistCatalog specialistCatalog(SpecialistProperties properties) {
        return new ConfiguredSpecialistCatalog(properties);
    }

    /**
     * Groups setup properties under one binding prefix for injection into the defaults service.
     * @param maxPlayers maximum human/AI capacity, initially six and bounded by supported firefighters
     * @param modes configured mode defaults, required for every supported mode
     * @param difficulties configured preparation presets, required for every supported difficulty
     */
    @ConfigurationProperties("firefighters.setup")
    record SetupProperties(@DefaultValue("6") int maxPlayers,
                           Map<GameMode, ModeProperties> modes,
                           Map<Difficulty, DifficultyProperties> difficulties) {
        /**
         * Validates deployment limits; catalog completeness is checked by the defaults service.
         * @throws IllegalArgumentException if maximum capacity is outside 1–8
         */
        public SetupProperties {
            if (maxPlayers < 1 || maxPlayers > 8) {
                throw new IllegalArgumentException("Setup max-players must be between 1 and 8");
            }
        }

        /**
         * Binds mode values while their identity and runtime strategy are supplied separately.
         * @param defaultDifficulty initial difficulty selection
         * @param options baseline rule options
         * @param hotspotCounts firefighter-count contributions to the derived hotspot count
         */
        public record ModeProperties(Difficulty defaultDifficulty, RuleOptions options,
                                     Map<Integer, Integer> hotspotCounts) {}

        /**
         * Binds difficulty values whose identity is supplied by the YAML map key.
         * @param options preparation option overlay
         * @param hotspotBonus difficulty contribution to the derived hotspot count
         */
        public record DifficultyProperties(RuleOptions options, int hotspotBonus) {}
    }

    /**
     * Groups ID-keyed specialist definitions under the gameplay binding prefix.
     * @param specialists numeric metadata keyed by stable specialist ID
     */
    @ConfigurationProperties("firefighters.gameplay")
    record SpecialistProperties(Map<String, Parameters> specialists) {
        /**
         * Binds numeric defaults without duplicating specialist IDs already supplied by YAML map keys.
         * @param generalAp normal AP allowance
         * @param bonusAp additional non-savable AP, default zero
         * @param extinguishingMultiplier ordinary extinguishing multiplier, default one
         * @param demolitionAp optional demolition AP override
         * @param cannonAp optional cannon AP override
         */
        public record Parameters(int generalAp, @DefaultValue("0") int bonusAp,
                                 @DefaultValue("1") int extinguishingMultiplier,
                                 Integer demolitionAp, Integer cannonAp) {}
    }

    /** Joins configuration with mode strategies into a validated defaults lookup. */
    private static final class ConfiguredSetupDefaults implements SetupDefaults {
        private final EnumMap<GameMode, ModeDefaults> modes = new EnumMap<>(GameMode.class);
        private final EnumMap<Difficulty, DifficultyDefaults> difficulties = new EnumMap<>(Difficulty.class);
        private final SetupLimits limits;

        /**
         * Snapshots configured defaults and associates each mode with its runtime strategy.
         * @throws IllegalArgumentException if a mode, difficulty, strategy, or hot-spot contribution is missing or invalid
         */
        ConfiguredSetupDefaults(SetupProperties properties, List<GameModeStrategy> strategies) {
            limits = new SetupLimits(properties.maxPlayers(), 1, 8);
            for (var mode : GameMode.values()) {
                var values = properties.modes() == null ? null : properties.modes().get(mode);
                if (values == null || values.options() == null || values.defaultDifficulty() == null
                        || values.hotspotCounts() == null) {
                    throw new IllegalArgumentException("Missing setup defaults for mode " + mode);
                }
                for (int count = limits.minFirefighters(); count <= limits.maxFirefighters(); count++) {
                    var contribution = values.hotspotCounts().get(count);
                    if (contribution == null || contribution < 0) {
                        throw new IllegalArgumentException("Invalid hot-spot contribution for mode " + mode
                            + " and firefighter count " + count);
                    }
                }
                var matches = strategies.stream().filter(strategy -> strategy.mode() == mode).toList();
                if (matches.size() != 1) {
                    throw new IllegalArgumentException("Expected one strategy for mode " + mode);
                }
                modes.put(mode, new ModeDefaults(mode, matches.getFirst(), values.defaultDifficulty(),
                    values.options(), values.hotspotCounts()));
            }
            for (var difficulty : Difficulty.values()) {
                var values = properties.difficulties() == null ? null : properties.difficulties().get(difficulty);
                if (values == null || values.options() == null || values.hotspotBonus() < 0) {
                    throw new IllegalArgumentException("Missing or invalid setup defaults for difficulty " + difficulty);
                }
                difficulties.put(difficulty, new DifficultyDefaults(difficulty, values.options(), values.hotspotBonus()));
            }
        }

        @Override public ModeDefaults mode(GameMode mode) {
            if (mode == null) throw new IllegalArgumentException("Game mode is required");
            return modes.get(mode);
        }

        @Override public DifficultyDefaults difficulty(Difficulty difficulty) {
            if (difficulty == null) throw new IllegalArgumentException("Difficulty is required");
            return difficulties.get(difficulty);
        }

        @Override public SetupLimits limits() { return limits; }
    }

    /** Combines map-key IDs with bound values into an immutable specialist lookup. */
    private static final class ConfiguredSpecialistCatalog implements SpecialistCatalog {
        private final Map<String, Specialist> byId;
        private final List<Specialist> all;

        /**
         * Snapshots the configured specialists as immutable metadata.
         * @throws IllegalArgumentException if the catalog is empty or a definition is missing or invalid
         */
        ConfiguredSpecialistCatalog(SpecialistProperties properties) {
            if (properties.specialists() == null || properties.specialists().isEmpty()) {
                throw new IllegalArgumentException("At least one specialist must be configured");
            }
            var definitions = new TreeMap<String, Specialist>();
            properties.specialists().forEach((id, values) -> {
                if (values == null) throw new IllegalArgumentException("Missing specialist metadata: " + id);
                definitions.put(id, new Specialist(id, values.generalAp(), values.bonusAp(),
                    values.extinguishingMultiplier(), values.demolitionAp(), values.cannonAp()));
            });
            byId = Map.copyOf(definitions);
            all = List.copyOf(definitions.values());
        }

        @Override public Specialist get(String id) {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Specialist ID is required");
            var specialist = byId.get(id);
            if (specialist == null) throw new IllegalArgumentException("Unknown specialist: " + id);
            return specialist;
        }

        @Override public List<Specialist> all() { return all; }
    }
}
