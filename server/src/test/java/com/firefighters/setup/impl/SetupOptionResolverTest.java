package com.firefighters.setup.impl;

import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import com.firefighters.setup.SetupDefaults;
import com.firefighters.setup.spring.SetupConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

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

    private static GameConfig config(GameMode mode, Difficulty difficulty, int firefighters, RuleOptions overrides) {
        var settings = new GameSettings("Battle with Fire", 1, 0, AiPolicy.AUTOFILL, firefighters, mode, difficulty, true);
        return new GameConfig(null, settings, overrides);
    }
}
