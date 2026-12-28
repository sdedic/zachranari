package com.firefighters.setup.impl;

import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSetupService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"firefighters.setup.modes.regular.default-difficulty=HERO",
        "firefighters.setup.modes.family.default-difficulty=ADVANCED"})
@ActiveProfiles("test")
class GameSetupServiceIntegrationTest {
    @Autowired GameSetupService service;
    @Autowired GameRepository games;
    @Autowired JsonMapper json;

    @Test
    void defaultsUseModeConfiguredDifficultyAndExplicitOverridesWithoutWritesOrLeakedStrategies() {
        long count = games.count();
        var configured = service.defaults(GameMode.REGULAR, null);
        assertThat(configured.core().difficulty()).isEqualTo(Difficulty.HERO);
        assertThat(configured.options().getSetup().getExplosions()).isEqualTo(4);
        assertThat(configured.options().getSetup().getHotspotCount()).isEqualTo(6);
        var gentle = service.defaults(GameMode.REGULAR, Difficulty.FAMILY);
        assertThat(gentle.options().getSetup().getExplosions()).isZero();
        assertThat(gentle.options().getGameplay().getSpecialists()).isTrue();
        var family = service.defaults(GameMode.FAMILY, null);
        assertThat(family.core().difficulty()).isEqualTo(Difficulty.ADVANCED);
        assertThat(family.options().getGameplay().getVehicles()).isFalse();
        var body = json.readTree(json.writeValueAsString(configured));
        assertThat(body.size()).isEqualTo(2);
        assertThat(body.has("version")).isFalse();
        assertThat(body.has("specialists")).isFalse();
        assertThat(body.has("strategy")).isFalse();
        assertThat(body.path("core").has("version")).isFalse();
        var definitions = service.specialists();
        assertThat(definitions).hasSize(8);
        assertThat(definitions).extracting(definition -> definition.id()).contains("medic", "driver");
        assertThat(definitions.stream().filter(definition -> definition.id().equals("medic")).findFirst()
            .orElseThrow().generalAp()).isEqualTo(4);
        assertThat(configured.options().getSetup().getRoles()).contains("medic", "driver");
        configured.options().getSetup().getRoles().clear();
        assertThat(service.defaults(GameMode.REGULAR, null).options().getSetup().getRoles()).hasSize(8);
        assertFailure(() -> service.defaults(null, null), Reason.INVALID_INPUT);
        assertThat(games.count()).isEqualTo(count);
    }

    private static void assertFailure(Runnable action, Reason reason) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(GameException.class,
            error -> assertThat(error.reason()).isEqualTo(reason));
    }
}
