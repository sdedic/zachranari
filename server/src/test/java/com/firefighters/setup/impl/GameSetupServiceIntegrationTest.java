package com.firefighters.setup.impl;

import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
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
    @Autowired JsonMapper json;

    @Test
    void defaultsUseConfiguredDifficultyAndExplicitSelectionWithSeparateMetadata() {
        var configured = service.defaults(GameMode.REGULAR, null);
        assertThat(configured.core().difficulty()).isEqualTo(Difficulty.HERO);
        assertThat(configured.options().getSetup().getExplosions()).isEqualTo(4);
        var gentle = service.defaults(GameMode.REGULAR, Difficulty.FAMILY);
        assertThat(gentle.options().getSetup().getExplosions()).isZero();
        var family = service.defaults(GameMode.FAMILY, null);
        assertThat(family.core().difficulty()).isEqualTo(Difficulty.ADVANCED);
        var body = json.readTree(json.writeValueAsString(configured));
        assertThat(body.size()).isEqualTo(2);
        var definitions = service.specialists();
        assertThat(definitions).extracting(definition -> definition.id()).contains("medic", "driver");
        assertFailure(() -> service.defaults(null, null), Reason.INVALID_INPUT);
    }

    private static void assertFailure(Runnable action, Reason reason) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(GameException.class,
            error -> assertThat(error.reason()).isEqualTo(reason));
    }
}
