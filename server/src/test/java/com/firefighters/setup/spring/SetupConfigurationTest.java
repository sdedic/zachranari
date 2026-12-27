package com.firefighters.setup.spring;

import com.firefighters.setup.Difficulty;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.SetupLimits;
import com.firefighters.setup.SetupOptions;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.impl.SetupOptionResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SetupConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(SetupConfiguration.class, SetupOptionResolver.class);

    @Test
    void publishesModesPresetsAndDefaultLimits() {
        context.run(app -> {
            assertThat(app).hasNotFailed();
            var defaults = app.getBean(SetupDefaults.class);
            assertThat(defaults.limits()).isEqualTo(new SetupLimits(6, 1, 8));
            for (var selected : GameMode.values()) {
                var mode = defaults.mode(selected);
                assertThat(mode.mode()).isEqualTo(selected);
                assertThat(mode.strategy().mode()).isEqualTo(mode.mode());
                assertThat(mode.defaultDifficulty()).isEqualTo(selected == GameMode.FAMILY ? Difficulty.FAMILY : Difficulty.BASIC);
                assertThat(mode.options().getSetup().getRoles()).containsExactly(
                    "generalist", "medic", "commander", "thermal", "foam", "hazmat", "rescue", "driver");
                assertThat(mode.options().getGameplay().getClearSector()).isTrue();
                assertThat(mode.options().getGameplay().getLoseSavedAp()).isTrue();
            }
            var family = defaults.mode(GameMode.FAMILY).options().mergeFrom(defaults.difficulty(Difficulty.FAMILY).options());
            var regular = defaults.mode(GameMode.REGULAR).options();
            assertThat(family.getGameplay().getSpecialists()).isFalse();
            assertThat(regular.getGameplay().getSpecialists()).isTrue();
        });
    }

    @Test
    void suppliesEveryPresetForEitherGameMode() {
        context.run(app -> {
            var defaults = app.getBean(SetupDefaults.class);
            assertPreset(defaults, Difficulty.FAMILY, 0, 0, 0, 0);
            assertPreset(defaults, Difficulty.BASIC, 3, 3, 0, 6);
            assertPreset(defaults, Difficulty.ADVANCED, 3, 4, 3, 6);
            assertPreset(defaults, Difficulty.HERO, 4, 5, 3, 12);
        });
    }

    @Test
    void mutableOptionsCannotChangeCatalogDefaults() {
        context.run(app -> {
            var defaults = app.getBean(SetupDefaults.class);
            var regular = defaults.mode(GameMode.REGULAR);
            var hero = defaults.difficulty(Difficulty.HERO);
            var options = regular.options().mergeFrom(hero.options());
            options.getSetup().getRoles().clear();
            options.getSetup().setExplosions(0);
            options.getGameplay().setHazards(false);
            assertThat(regular.options().getSetup().getExplosions()).isEqualTo(3);
            assertThat(regular.options().getSetup().getRoles()).hasSize(8);
            assertThat(regular.options().getGameplay().getHazards()).isTrue();
            assertThat(hero.options().getSetup().getExplosions()).isEqualTo(4);
        });
    }

    @Test
    void bindsConfiguredPlayerMaximum() {
        for (int maximum : new int[]{1, 8}) {
            context.withPropertyValues("firefighters.setup.max-players=" + maximum).run(app -> {
                assertThat(app).hasNotFailed();
                assertThat(app.getBean(SetupDefaults.class).limits().maxPlayers()).isEqualTo(maximum);
            });
        }
        for (int maximum : new int[]{0, 9}) {
            context.withPropertyValues("firefighters.setup.max-players=" + maximum).run(app ->
                assertThat(app).hasFailed());
        }
    }

    @Test
    void calculatesCombinedHotspotDefaultForEveryModeDifficultyAndFirefighterCount() {
        context.run(app -> {
            var resolver = app.getBean(SetupOptionResolver.class);
            int[] firefighterContributions = {0, 0, 2, 3, 3, 3, 3, 3};
            for (var difficulty : Difficulty.values()) {
                int difficultyContribution = switch (difficulty) {
                    case FAMILY, BASIC -> 0;
                    case ADVANCED, HERO -> 3;
                };
                for (var mode : GameMode.values()) {
                    for (int firefighters = 1; firefighters <= 8; firefighters++) {
                        var core = settingsFor(mode, difficulty, firefighters);
                        int expected = 0;
                        if (difficulty != Difficulty.FAMILY) {
                            expected = difficultyContribution;
                            if (mode == GameMode.REGULAR) expected += firefighterContributions[firefighters - 1];
                        }
                        assertThat(resolver.hotspotCount(core, new SetupOptions())).isEqualTo(expected);
                    }
                }
            }
        });
    }

    @Test
    void preservesExplicitHotspotCountAcrossSettingChangesAndRestoresCalculationWhenCleared() {
        context.run(app -> {
            var resolver = app.getBean(SetupOptionResolver.class);
            var core = settingsFor(GameMode.REGULAR, Difficulty.ADVANCED, 5);
            var overrides = new SetupOptions();
            assertThat(resolver.hotspotCount(core, overrides)).isEqualTo(6);
            assertThat(overrides.getHotspotCount()).isNull();
            overrides.setHotspotCount(0);
            assertThat(resolver.hotspotCount(core, overrides)).isZero();
            core = settingsFor(core.mode(), Difficulty.HERO, 3);
            assertThat(resolver.hotspotCount(core, overrides)).isZero();
            overrides.setHotspotCount(9);
            assertThat(resolver.hotspotCount(core, overrides)).isEqualTo(9);
            core = settingsFor(GameMode.FAMILY, core.difficulty(), core.firefighters());
            assertThat(resolver.hotspotCount(core, overrides)).isEqualTo(9);
            overrides.setHotspotCount(null);
            assertThat(resolver.hotspotCount(core, overrides)).isEqualTo(3);
            core = settingsFor(core.mode(), Difficulty.FAMILY, core.firefighters());
            assertThat(resolver.hotspotCount(core, overrides)).isZero();
            core = settingsFor(GameMode.REGULAR, Difficulty.HERO, core.firefighters());
            assertThat(resolver.hotspotCount(core, overrides)).isEqualTo(5);
            assertThat(resolver.hotspotCount(core, null)).isEqualTo(5);
        });
    }

    @Test
    void familyModeUsesConfiguredFamilyDifficultyDefaults() {
        context.withPropertyValues("firefighters.setup.difficulties.family.options.setup.hotspot-count=4").run(app -> {
            var resolver = app.getBean(SetupOptionResolver.class);
            var core = new GameSettings();
            assertThat(resolver.hotspotCount(core, new SetupOptions())).isEqualTo(4);
            core = settingsFor(GameMode.REGULAR, core.difficulty(), core.firefighters());
            assertThat(resolver.hotspotCount(core, new SetupOptions())).isEqualTo(4);
        });
    }

    @Test
    void rejectsUnsupportedFirefighterCountsWhenCalculatingHotspots() {
        context.run(app -> {
            var resolver = app.getBean(SetupOptionResolver.class);
            for (int firefighters : new int[]{0, 9}) {
                var core = settingsFor(GameMode.REGULAR, Difficulty.BASIC, firefighters);
                assertThatThrownBy(() -> resolver.hotspotCount(core, null))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unsupported firefighter count");
            }
        });
    }

    @Test
    void readsModeDifficultyAndHotspotDefaultsFromConfiguration() {
        context.withPropertyValues(
            "firefighters.setup.modes.regular.default-difficulty=HERO",
            "firefighters.setup.modes.regular.options.gameplay.cannon=false",
            "firefighters.setup.modes.regular.options.gameplay.ap=7",
            "firefighters.setup.modes.regular.options.setup.roles[0]=medic",
            "firefighters.setup.modes.regular.hotspot-counts[5]=4",
            "firefighters.setup.difficulties.hero.options.setup.explosions=8",
            "firefighters.setup.difficulties.hero.options.setup.hazard-count=0",
            "firefighters.setup.difficulties.hero.hotspot-bonus=2"
        ).run(app -> {
            assertThat(app).hasNotFailed();
            var defaults = app.getBean(SetupDefaults.class);
            var regular = defaults.mode(GameMode.REGULAR);
            assertThat(regular.defaultDifficulty()).isEqualTo(Difficulty.HERO);
            assertThat(regular.options().getGameplay().getCannon()).isFalse();
            assertThat(regular.options().getGameplay().getAp()).isEqualTo(7);
            assertThat(regular.options().getSetup().getRoles()).containsExactly("medic");
            assertThat(regular.options().getGameplay().getVehicles()).isTrue();
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getExplosions()).isEqualTo(8);
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getHazardCount()).isZero();
            assertThat(defaults.difficulty(Difficulty.BASIC).options().getSetup().getExplosions()).isEqualTo(3);
            var resolver = app.getBean(SetupOptionResolver.class);
            var settings = settingsFor(GameMode.REGULAR, Difficulty.HERO, 5);
            assertThat(resolver.hotspotCount(settings, null)).isEqualTo(6);
            var overrides = new SetupOptions().setHotspotCount(0);
            assertThat(resolver.hotspotCount(settings, overrides)).isZero();
        });
    }

    @Test
    void loadsProfileSpecificGameDefaultsInAdditionToTheImportedBase() {
        context.withPropertyValues("spring.profiles.active=preset").run(app -> {
            assertThat(app).hasNotFailed();
            var defaults = app.getBean(SetupDefaults.class);
            assertThat(defaults.mode(GameMode.REGULAR).options().getGameplay().getCannon()).isFalse();
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getExplosions()).isEqualTo(7);
            assertThat(defaults.difficulty(Difficulty.HERO).options().getSetup().getHazardCount()).isEqualTo(5);
            assertThat(defaults.difficulty(Difficulty.BASIC).options().getSetup().getExplosions()).isEqualTo(3);
            assertThat(defaults.mode(GameMode.FAMILY).options()
                .mergeFrom(defaults.difficulty(Difficulty.FAMILY).options()).getSetup().getExplosions()).isZero();
        });
    }

    @Test
    void configuredHotspotCountUsesDifficultyThenModeDefaultsBeforeDynamicCalculation() {
        context.withPropertyValues(
            "firefighters.setup.modes.regular.options.setup.hotspot-count=2",
            "firefighters.setup.difficulties.hero.options.setup.hotspot-count=5"
        ).run(app -> {
            var resolver = app.getBean(SetupOptionResolver.class);
            var core = settingsFor(GameMode.REGULAR, Difficulty.HERO, 5);
            assertThat(resolver.hotspotCount(core, null)).isEqualTo(5);
            assertThat(resolver.hotspotCount(core, new SetupOptions().setHotspotCount(0))).isZero();
            core = settingsFor(core.mode(), Difficulty.BASIC, core.firefighters());
            assertThat(resolver.hotspotCount(core, null)).isEqualTo(2);
            core = settingsFor(GameMode.FAMILY, core.difficulty(), core.firefighters());
            assertThat(resolver.hotspotCount(core, null)).isZero();
        });
    }

    @Test
    void rejectsMissingOrInvalidDefaultsAtStartup() {
        assertThatThrownBy(() -> new SetupConfiguration().setupDefaults(
            new SetupConfiguration.SetupProperties(6, null, null)))
            .isInstanceOf(IllegalArgumentException.class).hasMessage("Missing setup defaults for mode FAMILY");
        context.withPropertyValues("firefighters.setup.modes.family.default-difficulty=").run(app -> {
            assertThat(app).hasFailed();
            assertThat(app.getStartupFailure()).hasRootCauseMessage("Missing setup defaults for mode FAMILY");
        });
        context.withPropertyValues("firefighters.setup.difficulties.hero.hotspot-bonus=-1").run(app -> {
            assertThat(app).hasFailed();
            assertThat(app.getStartupFailure()).hasRootCauseMessage("Missing or invalid setup defaults for difficulty HERO");
        });
        context.withPropertyValues("firefighters.setup.modes.regular.hotspot-counts[5]=-1").run(app -> {
            assertThat(app).hasFailed();
            assertThat(app.getStartupFailure()).hasRootCauseMessage(
                "Invalid hot-spot contribution for mode REGULAR and firefighter count 5");
        });
    }

    @Test
    void lookupsRejectNullSelections() {
        context.run(app -> {
            var defaults = app.getBean(SetupDefaults.class);
            assertThatThrownBy(() -> defaults.mode(null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Game mode is required");
            assertThatThrownBy(() -> defaults.difficulty(null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Difficulty is required");
        });
    }

    private static GameSettings settingsFor(GameMode mode, Difficulty difficulty, int firefighters) {
        return new GameSettings("Battle with Fire", 1, 1, 0, AiPolicy.AUTOFILL, firefighters, mode, difficulty, true);
    }

    private static void assertPreset(SetupDefaults defaults, Difficulty difficulty, int explosions,
                                      int hazards, int hotSpots, int reserve) {
        var overlay = defaults.difficulty(difficulty).options();
        for (var mode : GameMode.values()) {
            var options = defaults.mode(mode).options().mergeFrom(overlay);
            assertThat(options.getSetup().getExplosions()).isEqualTo(explosions);
            assertThat(options.getSetup().getHazardCount()).isEqualTo(hazards);
            assertThat(defaults.difficulty(difficulty).hotspotBonus()).isEqualTo(hotSpots);
            if (difficulty == Difficulty.FAMILY) {
                assertThat(options.getSetup().getHotspotCount()).isZero();
            } else {
                assertThat(options.getSetup().getHotspotCount()).isNull();
            }
            assertThat(options.getSetup().getReserveHotSpots()).isEqualTo(reserve);
            assertThat(options.getGameplay().getSpecialists()).isEqualTo(mode == GameMode.REGULAR);
            assertThat(options.getGameplay().getVehicles()).isEqualTo(mode == GameMode.REGULAR);
            assertThat(overlay.getGameplay().getSpecialists()).isNull();
        }
    }
}
