package com.firefighters.setup.impl;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.PlayerCapacity;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.spring.SetupConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SetupOptionResolverTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(SetupConfiguration.class, SetupOptionResolver.class);

    @Test
    void resolvesAllModeDifficultyAndFirefighterCombinationsThroughPublicService() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            int[] contributions = {0, 0, 2, 3, 3, 3, 3, 3};
            for (var mode : GameMode.values()) {
                for (var difficulty : Difficulty.values()) {
                    for (int firefighters = 1; firefighters <= 8; firefighters++) {
                        var config = config(mode, difficulty, firefighters, null);
                        var result = resolver.resolve(config);
                        int expected = difficulty == Difficulty.ADVANCED || difficulty == Difficulty.HERO ? 3 : 0;
                        if (mode == GameMode.REGULAR && difficulty != Difficulty.FAMILY) {
                            expected += contributions[firefighters - 1];
                        }
                        assertThat(result.getSetup().getHotspotCount()).isEqualTo(expected);
                        assertThat(result.getGameplay().getSpecialists()).isEqualTo(mode == GameMode.REGULAR);
                        assertThat(result.getGameplay().getAp()).isEqualTo(4);
                        assertThat(config.options().getSetup().getHotspotCount()).isNull();
                    }
                }
            }
            assertThat(resolver.resolve(new GameConfig()).getSetup().getExplosions()).isZero();
        });
    }

    @Test
    void overlaysUserThenDifficultyThenModeIncludingFalseZeroAndEmptyRoles() {
        context.withPropertyValues(
            "firefighters.setup.modes.regular.options.setup.hotspot-count=2",
            "firefighters.setup.difficulties.hero.options.setup.hotspot-count=5",
            "firefighters.setup.difficulties.hero.options.gameplay.cannon=false"
        ).run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of()).setHazardCount(0).setHotspotCount(0);
            overrides.getGameplay().setHazards(false).setAp(0);
            var result = resolver.resolve(config(GameMode.REGULAR, Difficulty.HERO, 5, overrides));
            assertThat(result.getSetup().getRoles()).isEmpty();
            assertThat(result.getSetup().getHazardCount()).isZero();
            assertThat(result.getSetup().getHotspotCount()).isZero();
            assertThat(result.getSetup().getExplosions()).isEqualTo(4);
            assertThat(result.getGameplay().getHazards()).isFalse();
            assertThat(result.getGameplay().getAp()).isZero();
            assertThat(result.getGameplay().getCannon()).isFalse();
            assertThat(result.getGameplay().getVehicles()).isTrue();
            assertThat(resolver.resolve(config(GameMode.REGULAR, Difficulty.HERO, 5, null))
                .getSetup().getHotspotCount()).isEqualTo(5);
            assertThat(resolver.resolve(config(GameMode.REGULAR, Difficulty.BASIC, 5, null))
                .getSetup().getHotspotCount()).isEqualTo(2);
        });
    }

    @Test
    void settingChangesRecomputeInheritedValuesAndResetRestoresDefaults() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getGameplay().setHazards(false);
            var original = config(GameMode.REGULAR, Difficulty.ADVANCED, 5, overrides);
            assertThat(resolver.resolve(original).getSetup().getHotspotCount()).isEqualTo(6);
            var changed = config(GameMode.REGULAR, Difficulty.HERO, 3, overrides);
            assertThat(resolver.resolve(changed).getSetup().getHotspotCount()).isEqualTo(5);
            assertThat(resolver.resolve(changed).getSetup().getExplosions()).isEqualTo(4);
            assertThat(resolver.resolve(changed).getGameplay().getHazards()).isFalse();
            overrides.getSetup().setHotspotCount(9);
            var family = config(GameMode.FAMILY, Difficulty.HERO, 3, overrides);
            assertThat(resolver.resolve(family).getSetup().getHotspotCount()).isEqualTo(9);
            assertThat(resolver.resolve(family).getGameplay().getVehicles()).isFalse();
            overrides.getSetup().setHotspotCount(null);
            assertThat(resolver.resolve(family).getSetup().getHotspotCount()).isEqualTo(3);
            var reset = new GameConfig(changed.version(), changed.core(), new RuleOptions());
            assertThat(resolver.resolve(reset).getGameplay().getHazards()).isTrue();
            assertThat(changed.options().getGameplay().getHazards()).isFalse();
            assertThat(changed.options().getSetup().getExplosions()).isNull();
        });
    }

    @Test
    void resolvedTreesAreIndependentOfSavedOverridesDefaultsAndOtherResults() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of("medic", "driver"));
            overrides.getGameplay().setHazards(false);
            var config = config(GameMode.REGULAR, Difficulty.HERO, 5, overrides);
            var result = resolver.resolve(config);
            result.getSetup().getRoles().clear();
            result.getSetup().setExplosions(0);
            result.getGameplay().setHazards(true);
            assertThat(overrides.getSetup().getRoles()).containsExactly("medic", "driver");
            assertThat(overrides.getSetup().getExplosions()).isNull();
            assertThat(overrides.getGameplay().getHazards()).isFalse();
            var next = resolver.resolve(config);
            assertThat(next.getSetup().getRoles()).containsExactly("medic", "driver");
            assertThat(next.getSetup().getExplosions()).isEqualTo(4);
            assertThat(next.getGameplay().getHazards()).isFalse();
            next.getSetup().getRoles().add("generalist");
            assertThat(overrides.getSetup().getRoles()).hasSize(2);
            var defaults = app.getBean(SetupDefaults.class);
            assertThat(defaults.mode(GameMode.REGULAR).options().getSetup().getRoles()).hasSize(8);
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getExplosions()).isEqualTo(4);
        });
    }

    @Test
    void disabledFeaturesRetainExplicitAndInheritedPreparationCounts() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getGameplay().setHazards(false).setHotSpots(false);
            var config = config(GameMode.REGULAR, Difficulty.HERO, 5, overrides);
            var result = resolver.resolve(config);
            assertThat(result.getSetup().getHazardCount()).isEqualTo(5);
            assertThat(result.getSetup().getHotspotCount()).isEqualTo(6);
            assertThat(result.getSetup().getReserveHotSpots()).isEqualTo(12);
            overrides.getSetup().setHazardCount(7).setHotspotCount(8);
            result = resolver.resolve(config);
            assertThat(result.getSetup().getHazardCount()).isEqualTo(7);
            assertThat(result.getSetup().getHotspotCount()).isEqualTo(8);
        });
    }

    @Test
    void unresolvedApRemainsSpecialistDependentOrFallsBackWithoutSpecialists() {
        context.withPropertyValues("firefighters.setup.modes.regular.options.gameplay.ap=").run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            var config = config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isNull();
            overrides.getGameplay().setSpecialists(false);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isEqualTo(4);
            assertThat(overrides.getGameplay().getAp()).isNull();
            overrides.getGameplay().setAp(7);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isEqualTo(7);
        });
    }

    @Test
    void configuredApFallbackAppliesOnlyWhenMergedApIsUnsetAndSpecialistsAreDisabled() {
        context.withPropertyValues("firefighter.gameplay.default-ap=6").run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThat(resolver.resolve(new GameConfig()).getGameplay().getAp()).isEqualTo(4);
        });
        context.withPropertyValues(
            "firefighter.gameplay.default-ap=6",
            "firefighters.setup.modes.regular.options.gameplay.ap="
        ).run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            var config = config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isNull();
            overrides.getGameplay().setSpecialists(false);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isEqualTo(6);
            assertThat(overrides.getGameplay().getAp()).isNull();
            overrides.getGameplay().setAp(0);
            assertThat(resolver.resolve(config).getGameplay().getAp()).isZero();
        });
    }

    @Test
    void usesProfileDefaultsForEffectiveOptions() {
        context.withPropertyValues("spring.profiles.active=preset").run(app -> {
            var result = app.getBean(RuleOptionsResolver.class)
                .resolve(config(GameMode.REGULAR, Difficulty.HERO, 5, null));
            assertThat(result.getSetup().getExplosions()).isEqualTo(7);
            assertThat(result.getGameplay().getCannon()).isFalse();
            assertThat(result.getSetup().getHazardCount()).isEqualTo(5);
        });
    }

    @Test
    void rejectsMissingSelectionsAndUnsupportedContextForDynamicHotspots() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThatThrownBy(() -> resolver.resolve(null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Game configuration is required");
            assertThatThrownBy(() -> resolver.resolve(config(null, Difficulty.BASIC, 5, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Game mode is required");
            assertThatThrownBy(() -> resolver.resolve(config(GameMode.REGULAR, null, 5, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Difficulty is required");
            for (int firefighters : new int[]{0, 9}) {
                assertThatThrownBy(() -> resolver.resolve(config(GameMode.REGULAR, Difficulty.BASIC, firefighters, null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unsupported firefighter count");
            }
        });
    }

    @ParameterizedTest
    @CsvSource({
        "REPLACE,  4, 1, 1, 1, 2, 2, 3",
        "STRICT,   4, 1, 1, 1, 2, 2, 2",
        "AUTOFILL, 4, 1, 1, 3, 4, 0, 2",
        "REPLACE,  4, 0, 1, 0, 1, 3, 3",
        "STRICT,   4, 0, 1, 0, 1, 3, 3",
        "AUTOFILL, 4, 0, 1, 3, 4, 0, 3",
        "REPLACE,  4, 2, 2, 2, 4, 0, 2",
        "STRICT,   4, 2, 2, 2, 4, 0, 0",
        "AUTOFILL, 4, 2, 2, 2, 4, 0, 0",
        "REPLACE,  1, 0, 1, 0, 1, 0, 0",
        "STRICT,   1, 0, 1, 0, 1, 0, 0",
        "AUTOFILL, 1, 0, 1, 0, 1, 0, 0",
        "REPLACE,  8, 7, 1, 7, 8, 0, 7",
        "STRICT,   8, 7, 1, 7, 8, 0, 0",
        "AUTOFILL, 8, 7, 1, 7, 8, 0, 0",
        "REPLACE,  8, 0, 8, 0, 8, 0, 0",
        "STRICT,   8, 0, 8, 0, 8, 0, 0",
        "AUTOFILL, 8, 0, 8, 0, 8, 0, 0"
    })
    void calculatesPolicyCounts(AiPolicy policy, int players, int configuredAi, int humans,
                                int currentAi, int occupied, int empty, int available) {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var settings = settings(players, humans, configuredAi, policy);
            assertThat(resolver.capacity(settings))
                .isEqualTo(new PlayerCapacity(currentAi, occupied, empty, available));
            assertThat(settings.aiCount()).isEqualTo(configuredAi);
            assertThat(settings.humans()).isEqualTo(humans);
        });
    }

    @Test
    void exposesCapacityThroughPublicSpringContract() {
        context.run(app -> {
            assertThat(app).hasSingleBean(RuleOptionsResolver.class);
            assertThat(app.getBean(RuleOptionsResolver.class).capacity(new GameSettings()))
                .isEqualTo(new PlayerCapacity(0, 1, 0, 0));
        });
    }

    @Test
    void policyAndCapacityEditsRecalculateCountsWithoutChangingConfiguredAi() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var original = settings(4, 2, 1, AiPolicy.AUTOFILL);
            var initial = resolver.capacity(original);
            assertThat(initial).isEqualTo(new PlayerCapacity(2, 4, 0, 1));
            var strict = settings(4, original.humans(), original.aiCount(), AiPolicy.STRICT);
            assertThat(resolver.capacity(strict)).isEqualTo(new PlayerCapacity(1, 3, 1, 1));
            var replace = settings(4, strict.humans(), strict.aiCount(), AiPolicy.REPLACE);
            assertThat(resolver.capacity(replace)).isEqualTo(new PlayerCapacity(1, 3, 1, 2));
            var smaller = settings(3, replace.humans(), replace.aiCount(), replace.aiPolicy());
            assertThat(resolver.capacity(smaller)).isEqualTo(new PlayerCapacity(1, 3, 0, 1));
            var tooSmall = settings(2, smaller.humans(), smaller.aiCount(), smaller.aiPolicy());
            assertThatThrownBy(() -> resolver.capacity(tooSmall))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("existing humans");
            assertThat(resolver.capacity(original)).isEqualTo(initial);
            assertThat(original.aiCount()).isEqualTo(1);
            assertThat(original.humans()).isEqualTo(2);
        });
    }

    @Test
    void autofillTracksHumansUntilConfiguredMinimumIsReached() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var original = settings(4, 1, 1, AiPolicy.AUTOFILL);
            assertThat(resolver.capacity(original)).isEqualTo(new PlayerCapacity(3, 4, 0, 2));
            assertThat(resolver.capacity(settings(4, 2, 1, AiPolicy.AUTOFILL)))
                .isEqualTo(new PlayerCapacity(2, 4, 0, 1));
            assertThat(resolver.capacity(settings(4, 3, 1, AiPolicy.AUTOFILL)))
                .isEqualTo(new PlayerCapacity(1, 4, 0, 0));
            assertThatThrownBy(() -> resolver.capacity(settings(4, 4, 1, AiPolicy.AUTOFILL)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("existing humans");
            assertThat(resolver.capacity(original)).isEqualTo(new PlayerCapacity(3, 4, 0, 2));
            assertThat(original.humans()).isEqualTo(1);
        });
    }

    @ParameterizedTest
    @EnumSource(AiPolicy.class)
    void rejectsImpossibleCountsForEveryPolicy(AiPolicy policy) {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThatThrownBy(() -> resolver.capacity(settings(0, 1, 0, policy)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("capacity must be at least one");
            assertThatThrownBy(() -> resolver.capacity(settings(-1, 1, 0, policy)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("capacity must be at least one");
            for (int humans : new int[]{-1, 0, 5}) {
                assertThatThrownBy(() -> resolver.capacity(settings(4, humans, 1, policy)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Human count");
            }
            for (int configuredAi : new int[]{-1, 4, Integer.MAX_VALUE}) {
                assertThatThrownBy(() -> resolver.capacity(settings(4, 1, configuredAi, policy)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Configured AI count");
            }
            assertThatThrownBy(() -> resolver.capacity(settings(4, 3, 2, policy)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("existing humans");
        });
    }

    @Test
    void rejectsMissingSettingsOrPolicy() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThatThrownBy(() -> resolver.capacity(null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Game settings are required");
            assertThatThrownBy(() -> resolver.capacity(settings(4, 1, 1, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("AI policy is required");
        });
    }

    @Test
    void validatesFullCapacityAcrossModesPresetsPoliciesAndFirefighterCounts() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThat(resolver.validate(new GameConfig())).isEmpty();
            for (var mode : GameMode.values()) {
                for (var difficulty : Difficulty.values()) {
                    for (var policy : AiPolicy.values()) {
                        for (int firefighters = 1; firefighters <= 8; firefighters++) {
                            int players = Math.min(firefighters, 6);
                            var core = new GameSettings("Game", players, 1, players - 1, policy,
                                firefighters, mode, difficulty, true);
                            assertThat(resolver.validate(new GameConfig(null, core, null)))
                                .as("%s / %s / %s / %s firefighters", mode, difficulty, policy, firefighters)
                                .isEmpty();
                            assertThat(resolver.capacity(core)).isEqualTo(new PlayerCapacity(
                                players - 1, players, 0, policy == AiPolicy.REPLACE ? players - 1 : 0));
                        }
                    }
                }
            }
        });
    }

    @ParameterizedTest
    @CsvSource({
        "0, 1, 0, 5, core.players, outOfRange",
        "7, 1, 0, 8, core.players, outOfRange",
        "4, 0, 0, 5, core.humans, outOfRange",
        "4, 5, 0, 5, core.humans, outOfRange",
        "4, 1, -1, 5, core.aiCount, outOfRange",
        "4, 1, 4, 5, core.aiCount, outOfRange",
        "4, 3, 2, 5, core.aiCount, insufficientCapacity",
        "4, 1, 0, 0, core.firefighters, outOfRange",
        "4, 1, 0, 9, core.firefighters, outOfRange",
        "4, 1, 0, 3, core.firefighters, belowPlayerCapacity"
    })
    void reportsCapacityAndFirefighterViolations(int players, int humans, int ai, int firefighters,
                                               String path, String code) {
        context.run(app -> {
            var core = new GameSettings("Game", players, humans, ai, AiPolicy.AUTOFILL,
                firefighters, GameMode.REGULAR, Difficulty.BASIC, true);
            assertThat(app.getBean(RuleOptionsResolver.class).validate(new GameConfig(null, core, null)))
                .containsExactly(new DataFieldMessage(code, path));
        });
    }

    @Test
    void validatesCapacityAgainstConfiguredMaximum() {
        for (int maximum : new int[]{1, 8}) {
            context.withPropertyValues("firefighters.setup.max-players=" + maximum).run(app -> {
                var resolver = app.getBean(RuleOptionsResolver.class);
                var core = settings(maximum, 1, maximum - 1, AiPolicy.STRICT);
                assertThat(resolver.validate(new GameConfig(null, core, null))).isEmpty();
                core = settings(maximum + 1, 1, 0, AiPolicy.STRICT);
                assertThat(resolver.validate(new GameConfig(null, core, null)))
                    .contains(new DataFieldMessage("outOfRange", "core.players"));
            });
        }
    }

    @ParameterizedTest
    @EnumSource(AiPolicy.class)
    void validationPreservesExistingHumansForEveryPolicy(AiPolicy policy) {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var invalid = new GameConfig(null, settings(4, 3, 2, policy), null);
            assertThat(resolver.validate(invalid))
                .containsExactly(new DataFieldMessage("insufficientCapacity", "core.aiCount"));
            var corrected = new GameConfig(null, settings(4, 3, 1, policy), null);
            assertThat(resolver.validate(corrected)).isEmpty();
            assertThat(invalid.core().humans()).isEqualTo(3);
        });
    }

    @Test
    void collectsMissingSelectionsAndIndependentErrorsWithoutAttemptingDynamicDefaults() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            assertThat(resolver.validate(null)).containsExactly(new DataFieldMessage("required", ""));
            var core = new GameSettings("Game", 4, 1, 0, null, 0, null, null, true);
            var overrides = new RuleOptions();
            overrides.getSetup().setHazardCount(-1);
            assertThat(resolver.validate(new GameConfig(null, core, overrides))).containsExactly(
                new DataFieldMessage("required", "core.mode"),
                new DataFieldMessage("required", "core.difficulty"),
                new DataFieldMessage("required", "core.aiPolicy"),
                new DataFieldMessage("outOfRange", "core.firefighters"),
                new DataFieldMessage("negative", "options.setup.hazardCount"));
        });
    }

    @Test
    void validatesRoleIdentityAndUniquenessEvenWithoutSpecialists() {
        context.run(app -> {
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(Arrays.asList(null, "", "MEDIC", "unknown", "medic", "medic"));
            var config = config(GameMode.FAMILY, Difficulty.FAMILY, 5, overrides);
            assertThat(app.getBean(RuleOptionsResolver.class).validate(config)).containsExactly(
                new DataFieldMessage("unknownSpecialist", "options.setup.roles[0]"),
                new DataFieldMessage("unknownSpecialist", "options.setup.roles[1]"),
                new DataFieldMessage("unknownSpecialist", "options.setup.roles[2]"),
                new DataFieldMessage("unknownSpecialist", "options.setup.roles[3]"),
                new DataFieldMessage("duplicateSpecialist", "options.setup.roles[5]"));
        });
    }

    @Test
    void requiresEnoughDistinctKnownSpecialistsOnlyWhenEnabled() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of("medic", "driver"));
            assertThat(resolver.validate(config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides)))
                .containsExactly(new DataFieldMessage("insufficientSpecialists", "options.setup.roles"));
            assertThat(resolver.validate(config(GameMode.FAMILY, Difficulty.BASIC, 5, overrides))).isEmpty();
            overrides.getSetup().setRoles(List.of("medic", "medic", "medic", "medic", "unknown"));
            assertThat(resolver.validate(config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides)))
                .contains(new DataFieldMessage("insufficientSpecialists", "options.setup.roles"));
            overrides.getSetup().setRoles(List.of("medic", "driver", "commander", "thermal", "foam"));
            assertThat(resolver.validate(config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides))).isEmpty();
            overrides.getSetup().setRoles(List.of());
            assertThat(resolver.validate(config(GameMode.FAMILY, Difficulty.BASIC, 5, overrides))).isEmpty();
            assertThat(resolver.validate(config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides)))
                .contains(new DataFieldMessage("insufficientSpecialists", "options.setup.roles"));
        });
    }

    @Test
    void enabledCannonAndTransportRequireVehicles() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getGameplay().setVehicles(false);
            var config = config(GameMode.REGULAR, Difficulty.HERO, 5, overrides);
            assertThat(resolver.validate(config)).containsExactly(
                new DataFieldMessage("requiresVehicles", "options.gameplay.cannon"),
                new DataFieldMessage("requiresVehicles", "options.gameplay.transport"));
            overrides.getGameplay().setCannon(false).setTransport(false);
            assertThat(resolver.validate(config)).isEmpty();
            assertThat(resolver.resolve(config).getGameplay().getClearSector()).isTrue();
        });
    }

    @Test
    void treatmentNeedsAvailableMedic() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of("driver", "commander", "thermal", "foam", "hazmat"));
            var config = config(GameMode.REGULAR, Difficulty.BASIC, 5, overrides);
            assertThat(resolver.validate(config))
                .containsExactly(new DataFieldMessage("requiresMedic", "options.gameplay.treatment"));
            overrides.getGameplay().setTreatment(false);
            assertThat(resolver.validate(config)).isEmpty();
            overrides.getSetup().setRoles(List.of("medic", "driver", "commander", "thermal", "foam"));
            overrides.getGameplay().setTreatment(true);
            assertThat(resolver.validate(config)).isEmpty();
            overrides.getGameplay().setSpecialists(false);
            assertThat(resolver.validate(config))
                .containsExactly(new DataFieldMessage("requiresMedic", "options.gameplay.treatment"));
        });
    }

    @Test
    void rejectsNegativeNumbersEvenWhenTheirFeaturesAreDisabledAndAcceptsZero() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setHazardCount(-1).setExplosions(-1).setHotspotCount(-1).setReserveHotSpots(-1);
            overrides.getGameplay().setAp(-1);
            var config = config(GameMode.FAMILY, Difficulty.FAMILY, 5, overrides);
            var violations = resolver.validate(config);
            assertThat(violations).containsExactly(
                new DataFieldMessage("negative", "options.setup.hazardCount"),
                new DataFieldMessage("negative", "options.setup.explosions"),
                new DataFieldMessage("negative", "options.setup.hotspotCount"),
                new DataFieldMessage("negative", "options.setup.reserveHotSpots"),
                new DataFieldMessage("negative", "options.gameplay.ap"));
            assertThatThrownBy(() -> violations.clear()).isInstanceOf(UnsupportedOperationException.class);
            overrides.getSetup().setHazardCount(0).setExplosions(0).setHotspotCount(0).setReserveHotSpots(0);
            overrides.getGameplay().setAp(0);
            assertThat(resolver.validate(config)).isEmpty();
            assertThat(violations).hasSize(5);
        });
    }

    @Test
    void validDisabledCountsAndFamilyCustomizationsAreRetainedWithoutInventedUpperBounds() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setHazardCount(Integer.MAX_VALUE).setExplosions(7)
                .setHotspotCount(8).setReserveHotSpots(9).setRoles(List.of());
            overrides.getGameplay().setAp(Integer.MAX_VALUE).setVehicles(true).setCannon(true).setTransport(true);
            var config = config(GameMode.FAMILY, Difficulty.HERO, 5, overrides);
            assertThat(resolver.validate(config)).isEmpty();
            assertThat(overrides.getSetup().getHazardCount()).isEqualTo(Integer.MAX_VALUE);
            assertThat(overrides.getSetup().getRoles()).isEmpty();
            assertThat(resolver.resolve(config).getSetup().getHotspotCount()).isEqualTo(8);
        });
    }

    @Test
    void validatesEffectiveDefaultsAndAllowsExplicitCorrections() {
        context.withPropertyValues(
            "firefighters.setup.modes.regular.options.gameplay.ap=-1",
            "firefighters.setup.difficulties.hero.options.setup.hazard-count=-1"
        ).run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var overrides = new RuleOptions();
            var config = config(GameMode.REGULAR, Difficulty.HERO, 5, overrides);
            assertThat(resolver.validate(config)).containsExactly(
                new DataFieldMessage("negative", "options.setup.hazardCount"),
                new DataFieldMessage("negative", "options.gameplay.ap"));
            overrides.getSetup().setHazardCount(0);
            overrides.getGameplay().setAp(0);
            assertThat(resolver.validate(config)).isEmpty();
        });
    }

    @Test
    void validationDoesNotMaterializeDefaultsOrMutateSavedOverridesOrCatalogs() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var defaults = app.getBean(SetupDefaults.class);
            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of("medic", "driver", "commander", "thermal", "foam"));
            var config = config(GameMode.REGULAR, Difficulty.HERO, 5, overrides);
            assertThat(resolver.validate(config)).isEmpty();
            assertThat(overrides.getSetup().getRoles())
                .containsExactly("medic", "driver", "commander", "thermal", "foam");
            assertThat(overrides.getSetup().getHazardCount()).isNull();
            assertThat(overrides.getSetup().getHotspotCount()).isNull();
            assertThat(overrides.getGameplay().getSpecialists()).isNull();
            overrides.getGameplay().setHazards(false).setHotSpots(false);
            assertThat(resolver.validate(config)).isEmpty();
            assertThat(resolver.resolve(config).getSetup().getHazardCount()).isEqualTo(5);
            assertThat(resolver.resolve(config).getSetup().getHotspotCount()).isEqualTo(6);
            assertThat(defaults.mode(GameMode.REGULAR).options().getSetup().getRoles()).hasSize(8);
            assertThat(defaults.mode(GameMode.REGULAR).options().getGameplay().getHazards()).isTrue();
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getHazardCount()).isEqualTo(5);
        });
    }

    private static GameSettings settings(int players, int humans, int configuredAi, AiPolicy policy) {
        return new GameSettings("Battle with Fire", players, humans, configuredAi, policy,
            8, GameMode.FAMILY, Difficulty.FAMILY, true);
    }

    private static GameConfig config(GameMode mode, Difficulty difficulty, int firefighters, RuleOptions overrides) {
        var settings = new GameSettings("Battle with Fire", 1, 1, 0, AiPolicy.AUTOFILL, firefighters, mode, difficulty, true);
        return new GameConfig(null, settings, overrides);
    }
}
