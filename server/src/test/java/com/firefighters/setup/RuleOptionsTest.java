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
            .setSetup(new SetupOptions().setRoles(List.of("medic", "driver")).setExplosions(3).setHazardCount(3).setHotspotCount(3))
            .setGameplay(new GameplayOptions().setHazards(true).setLoseSavedAp(true).setAp(4));
        var level = new RuleOptions().setSetup(new SetupOptions().setExplosions(4).setHazardCount(5).setHotspotCount(6));
        var overrides = new RuleOptions()
            .setSetup(new SetupOptions().setRoles(List.of()).setHazardCount(0).setHotspotCount(0))
            .setGameplay(new GameplayOptions().setHazards(false).setAp(0));

        var merged = new RuleOptions(mode).mergeFrom(level).mergeFrom(overrides).mergeFrom(null);
        assertThat(merged.getSetup().getRoles()).isEmpty();
        assertThat(merged.getSetup().getExplosions()).isEqualTo(4);
        assertThat(merged.getSetup().getHazardCount()).isZero();
        assertThat(merged.getSetup().getHotspotCount()).isZero();
        assertThat(mode.getSetup().getHotspotCount()).isEqualTo(3);
        assertThat(level.getSetup().getHotspotCount()).isEqualTo(6);
        assertThat(merged.getGameplay().getHazards()).isFalse();
        assertThat(merged.getGameplay().getAp()).isZero();
        assertThat(merged.getGameplay().getLoseSavedAp()).isTrue();
        assertThat(mode.getSetup().getHazardCount()).isEqualTo(3);
        assertThat(level.getSetup().getHazardCount()).isEqualTo(5);
        assertThat(overrides.getSetup().getExplosions()).isNull();
        merged.getSetup().getRoles().add("generalist");
        assertThat(overrides.getSetup().getRoles()).isEmpty();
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
    void jsonRetainsInheritanceAndExplicitLeavesWithOnlyTwoOptionGroups() {
        var config = json.readValue("""
            {"version":7,"core":{"name":"Battle with Fire","players":4,"humans":2,"aiCount":1,
             "aiPolicy":"AUTOFILL","firefighters":5,"mode":"REGULAR","difficulty":"ADVANCED","randomRoles":true},
             "options":{"setup":{"roles":[],"explosions":0,"hotspotCount":0},"gameplay":{"hazards":false,"ap":null}}}
            """, GameConfig.class);
        var encoded = json.readTree(json.writeValueAsString(config));
        assertThat(encoded.path("version").asLong()).isEqualTo(7);
        assertThat(encoded.path("core").path("aiCount").asInt()).isEqualTo(1);
        assertThat(config.core().humans()).isEqualTo(2);
        assertThat(encoded.path("core").path("humans").asInt()).isEqualTo(2);
        assertThat(encoded.path("options").size()).isEqualTo(2);
        assertThat(encoded.path("options").path("setup").path("roles").isArray()).isTrue();
        assertThat(config.options().getSetup().getRoles()).isEmpty();
        assertThat(config.options().getSetup().getExplosions()).isZero();
        assertThat(config.options().getSetup().getHotspotCount()).isZero();
        assertThat(encoded.path("options").path("setup").path("hotspotCount").asInt()).isZero();
        assertThat(config.options().getGameplay().getHazards()).isFalse();
        assertThat(config.options().getGameplay().getAp()).isNull();
        assertThat(config.options().getGameplay().getCannon()).isNull();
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
        assertThat(core.name()).isEqualTo("Battle with Fire");
        assertThat(core.players()).isEqualTo(1);
        assertThat(core.humans()).isEqualTo(1);
        assertThat(core.aiCount()).isZero();
        assertThat(core.aiPolicy()).isEqualTo(AiPolicy.AUTOFILL);
        assertThat(core.firefighters()).isEqualTo(5);
        assertThat(core.mode()).isEqualTo(GameMode.FAMILY);
        assertThat(core.difficulty()).isEqualTo(Difficulty.FAMILY);
        assertThat(core.randomRoles()).isTrue();
        assertThat(json.readValue(json.writeValueAsString(core), GameSettings.class)).isEqualTo(core);
        assertThat(config.version()).isNull();
        assertThat(config.options().getSetup().getRoles()).isNull();
        assertThat(config.options().getSetup().getHotspotCount()).isNull();
        assertThat(config.options().getGameplay().getSpecialists()).isNull();
    }

    @Test
    void recordSettingsRoundTripIncludesActualHumans() {
        var core = new GameSettings("Custom game", 4, 2, 1, AiPolicy.STRICT, 6,
            GameMode.REGULAR, Difficulty.HERO, false);
        var config = new GameConfig(7L, core, new RuleOptions());
        var encoded = json.readTree(json.writeValueAsString(config));
        assertThat(encoded.size()).isEqualTo(3);
        assertThat(encoded.path("core").size()).isEqualTo(9);
        assertThat(encoded.path("core").path("players").asInt()).isEqualTo(4);
        assertThat(encoded.path("core").path("humans").asInt()).isEqualTo(2);
        var restored = json.readValue(encoded.toString(), GameConfig.class);
        assertThat(restored.version()).isEqualTo(7L);
        assertThat(restored.core()).isEqualTo(core);
        assertThat(restored.core().humans()).isEqualTo(2);
        assertThat(restored.core().randomRoles()).isFalse();
        restored.options().getGameplay().setHazards(false);
        assertThat(restored.options().getGameplay().getHazards()).isFalse();
    }

    @Test
    void omittedAndNullConfigurationComponentsKeepTheirDefaults() {
        for (String document : List.of("{}", "{\"core\":null,\"options\":null}")) {
            var config = json.readValue(document, GameConfig.class);
            assertThat(config.core()).isEqualTo(new GameSettings());
            assertThat(config.version()).isNull();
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
