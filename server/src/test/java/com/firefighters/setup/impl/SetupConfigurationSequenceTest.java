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
import com.firefighters.setup.spring.SetupConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class SetupConfigurationSequenceTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(SetupConfiguration.class, SetupOptionResolver.class);
    private final JsonMapper json = JsonMapper.builder().build();

    @ParameterizedTest
    @EnumSource(AiPolicy.class)
    void editsRoundTripWithoutMaterializingDefaultsThenChangeModeAndReset(AiPolicy policy) {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var initial = new GameConfig();
            assertThat(resolver.validate(initial)).isEmpty();
            assertThat(resolver.capacity(initial.core())).isEqualTo(new PlayerCapacity(0, 1, 0, 0));
            assertThat(resolver.resolve(initial).getSetup().getExplosions()).isZero();

            var overrides = new RuleOptions();
            overrides.getSetup().setRoles(List.of()).setHotspotCount(0);
            overrides.getGameplay().setSpecialists(false).setTreatment(false).setHazards(false);
            var edited = new GameConfig(7L, new GameSettings("Edited game", 4, 2, 1, policy,
                5, GameMode.REGULAR, Difficulty.HERO, false), overrides);
            assertThat(resolver.validate(edited)).isEmpty();
            var effective = resolver.resolve(edited);
            assertThat(effective.getSetup().getExplosions()).isEqualTo(4);
            assertThat(effective.getSetup().getHazardCount()).isEqualTo(5);
            assertThat(effective.getSetup().getHotspotCount()).isZero();
            assertThat(effective.getSetup().getRoles()).isEmpty();
            assertThat(effective.getGameplay().getHazards()).isFalse();

            var document = json.writeValueAsString(edited);
            var restored = json.readValue(document, GameConfig.class);
            assertThat(restored.version()).isEqualTo(7L);
            assertThat(restored.core()).isEqualTo(edited.core());
            assertThat(resolver.validate(restored)).isEmpty();
            assertThat(json.writeValueAsString(resolver.resolve(restored)))
                .isEqualTo(json.writeValueAsString(effective));
            assertThat(resolver.capacity(restored.core())).isEqualTo(resolver.capacity(edited.core()));
            assertThat(restored.options().getSetup().getExplosions()).isNull();
            assertThat(restored.options().getGameplay().getAp()).isNull();
            assertThat(json.writeValueAsString(restored)).isEqualTo(document);

            var changed = new GameConfig(restored.version(), new GameSettings("Edited game", 4, 2, 1,
                policy, 5, GameMode.FAMILY, Difficulty.ADVANCED, false), new RuleOptions(restored.options()));
            assertThat(resolver.validate(changed)).isEmpty();
            var changedEffective = resolver.resolve(changed);
            assertThat(changedEffective.getSetup().getExplosions()).isEqualTo(3);
            assertThat(changedEffective.getSetup().getHazardCount()).isEqualTo(4);
            assertThat(changedEffective.getSetup().getHotspotCount()).isZero();
            assertThat(changedEffective.getSetup().getRoles()).isEmpty();
            assertThat(changedEffective.getGameplay().getHazards()).isFalse();

            var reset = new GameConfig(changed.version(), changed.core(), new RuleOptions());
            assertThat(resolver.validate(reset)).isEmpty();
            var resetEffective = resolver.resolve(reset);
            assertThat(resetEffective.getSetup().getHotspotCount()).isEqualTo(3);
            assertThat(resetEffective.getSetup().getRoles()).hasSize(8);
            assertThat(resetEffective.getGameplay().getHazards()).isFalse();
            assertThat(reset.options().getSetup().getHotspotCount()).isNull();
            assertThat(reset.options().getGameplay().getHazards()).isNull();
            assertThat(json.writeValueAsString(restored)).isEqualTo(document);
            assertThat(initial.options().getGameplay().getSpecialists()).isNull();
        });
    }

    @ParameterizedTest
    @EnumSource(AiPolicy.class)
    void capacityEditsRejectHumanDisplacementThenAcceptCorrectedFullGame(AiPolicy policy) {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var original = new GameConfig(null, new GameSettings("Game", 4, 3, 1, policy,
                5, GameMode.REGULAR, Difficulty.BASIC, true), null);
            assertThat(resolver.validate(original)).isEmpty();

            var smaller = new GameConfig(null, new GameSettings("Game", 3, 3, 1, policy,
                5, GameMode.REGULAR, Difficulty.BASIC, true), new RuleOptions(original.options()));
            assertThat(resolver.validate(smaller))
                .containsExactly(new DataFieldMessage("insufficientCapacity", "core.aiCount"));

            var corrected = new GameConfig(null, new GameSettings("Game", 3, 3, 0, policy,
                5, GameMode.REGULAR, Difficulty.BASIC, true), smaller.options());
            var restored = json.readValue(json.writeValueAsString(corrected), GameConfig.class);
            assertThat(resolver.validate(restored)).isEmpty();
            assertThat(resolver.capacity(restored.core())).isEqualTo(new PlayerCapacity(0, 3, 0, 0));
            assertThat(resolver.resolve(restored).getSetup().getRoles()).hasSize(8);
            assertThat(resolver.validate(original)).isEmpty();
            assertThat(original.core().players()).isEqualTo(4);
            assertThat(original.core().aiCount()).isEqualTo(1);
        });
    }

    @Test
    void specialistSelectionCanBeRepairedThenResetWithoutChangingTheOriginalDraft() {
        context.run(app -> {
            var resolver = app.getBean(RuleOptionsResolver.class);
            var initial = new GameConfig(null, new GameSettings("Game", 1, 1, 0, AiPolicy.AUTOFILL,
                3, GameMode.REGULAR, Difficulty.BASIC, true), null);
            var draft = new GameConfig(initial.version(), initial.core(), new RuleOptions(initial.options()));
            draft.options().getSetup().setRoles(List.of("driver", "commander"));
            assertThat(resolver.validate(draft)).containsExactly(
                new DataFieldMessage("insufficientSpecialists", "options.setup.roles"),
                new DataFieldMessage("requiresMedic", "options.gameplay.treatment"));

            draft.options().getSetup().getRoles().add("medic");
            assertThat(resolver.validate(draft)).isEmpty();
            var restored = json.readValue(json.writeValueAsString(draft), GameConfig.class);
            assertThat(resolver.validate(restored)).isEmpty();
            assertThat(resolver.resolve(restored).getGameplay().getTreatment()).isTrue();

            restored.options().getSetup().setRoles(List.of());
            restored.options().getGameplay().setSpecialists(false).setTreatment(false);
            assertThat(resolver.validate(restored)).isEmpty();
            assertThat(resolver.resolve(restored).getSetup().getRoles()).isEmpty();

            var reset = new GameConfig(restored.version(), restored.core(), new RuleOptions());
            assertThat(resolver.validate(reset)).isEmpty();
            assertThat(resolver.resolve(reset).getSetup().getRoles()).hasSize(8);
            assertThat(resolver.resolve(reset).getGameplay().getTreatment()).isTrue();
            assertThat(draft.options().getSetup().getRoles()).containsExactly("driver", "commander", "medic");
            assertThat(initial.options().getSetup().getRoles()).isNull();
        });
    }
}
