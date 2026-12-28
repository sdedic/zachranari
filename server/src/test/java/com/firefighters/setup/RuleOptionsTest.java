package com.firefighters.setup;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleOptionsTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void mergesLayersWithoutLosingExplicitFalseZeroOrEmptySelection() {
        var mode = new RuleOptions()
            .setSetup(new SetupOptions().setRoles(List.of("medic", "driver")).setExplosions(3).setHazardCount(3))
            .setGameplay(new GameplayOptions().setHazards(true).setLoseSavedAp(true).setAp(4));
        var level = new RuleOptions().setSetup(new SetupOptions().setExplosions(4).setHazardCount(5));
        var overrides = new RuleOptions()
            .setSetup(new SetupOptions().setRoles(List.of()).setHazardCount(0))
            .setGameplay(new GameplayOptions().setHazards(false));

        var merged = new RuleOptions(mode).mergeFrom(level).mergeFrom(overrides).mergeFrom(null);
        assertThat(merged.getSetup().getRoles()).isEmpty();
        assertThat(merged.getSetup().getExplosions()).isEqualTo(4);
        assertThat(merged.getSetup().getHazardCount()).isZero();
        assertThat(merged.getGameplay().getHazards()).isFalse();
        assertThat(merged.getGameplay().getLoseSavedAp()).isTrue();
        assertThat(mode.getSetup().getHazardCount()).isEqualTo(3);
    }

    @Test
    void copyingAndMergingDoNotShareMutableRoleLists() {
        var roles = new ArrayList<>(List.of("medic", "driver"));
        var original = new RuleOptions().setSetup(new SetupOptions().setRoles(roles));
        roles.clear();
        var copy = new RuleOptions(original);
        var merged = new RuleOptions().mergeFrom(original);
        copy.getSetup().getRoles().clear();
        merged.getSetup().getRoles().add("generalist");
        assertThat(original.getSetup().getRoles()).containsExactly("medic", "driver");
    }

    @Test
    void jsonRetainsExplicitZeroAndInheritance() {
        var config = json.readValue("""
            {"core":{"name":"Battle with Fire","players":4,"humans":2,"aiCount":1,
             "aiPolicy":"AUTOFILL","firefighters":5,"mode":"REGULAR","difficulty":"ADVANCED","randomRoles":true},
             "options":{"setup":{"explosions":0},"gameplay":{"ap":null}}}
            """, GameConfig.class);
        var encoded = json.readTree(json.writeValueAsString(config));
        assertThat(config.options().getSetup().getExplosions()).isZero();
        assertThat(config.options().getGameplay().getAp()).isNull();
        assertThat(json.readValue(encoded.toString(), GameConfig.class))
            .usingRecursiveComparison().isEqualTo(config);
    }

    @Test
    void omittedAndNullGroupsBecomeEmptyMutableGroups() {
        for (String document : List.of("{}", "{\"setup\":null,\"gameplay\":null}")) {
            var options = json.readValue(document, RuleOptions.class);
            assertThat(options.getSetup()).isNotNull();
            assertThat(options.getSetup().getRoles()).isNull();
            assertThat(options.getGameplay()).isNotNull();
            assertThat(options.getGameplay().getHazards()).isNull();
            options.getGameplay().setHazards(false);
            assertThat(options.getGameplay().getHazards()).isFalse();
        }
    }

    @Test
    void baseSettingsStartWithAgreedDefaultsAndNoRuleOverrides() {
        var config = new GameConfig();
        var core = config.core();
        assertThat(core.mode()).isEqualTo(GameMode.FAMILY);
        assertThat(core.players()).isEqualTo(1);
        assertThat(config.options().getSetup().getRoles()).isNull();
    }

    @Test
    void recordSettingsRoundTripIncludesActualHumans() {
        var core = new GameSettings("Custom game", 4, 2, 1, AiPolicy.STRICT, 6,
            GameMode.REGULAR, Difficulty.HERO, false);
        var config = new GameConfig(core, new RuleOptions());
        var encoded = json.readTree(json.writeValueAsString(config));
        assertThat(encoded.size()).isEqualTo(2);
        var restored = json.readValue(encoded.toString(), GameConfig.class);
        assertThat(restored.core()).isEqualTo(core);
    }

    @Test
    void omittedAndNullConfigurationComponentsKeepTheirDefaults() {
        for (String document : List.of("{}", "{\"core\":null,\"options\":null}")) {
            var config = json.readValue(document, GameConfig.class);
            assertThat(config.core()).isEqualTo(new GameSettings());

            assertThat(config.options().getSetup().getRoles()).isNull();
            assertThat(config.options().getGameplay().getHazards()).isNull();
        }
    }

    @Test
    void suppliedCoreRequiresPrimitiveSettingsForConstructorBinding() {
        assertThatThrownBy(() -> json.readValue(
            "{\"core\":{\"mode\":\"FAMILY\",\"difficulty\":\"FAMILY\"}}", GameConfig.class))
            .isInstanceOf(tools.jackson.databind.exc.MismatchedInputException.class);
    }

    @Test
    void rejectsUnknownEnumValuesDuringBinding() {
        for (String document : List.of("{\"mode\":\"UNKNOWN\"}", "{\"difficulty\":\"UNKNOWN\"}",
                "{\"aiPolicy\":\"UNKNOWN\"}")) {
            assertThatThrownBy(() -> json.readValue(document, GameSettings.class)).isInstanceOf(RuntimeException.class);
        }
    }
}
