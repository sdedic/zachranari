package com.firefighters.game.impl;

import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.GameService;
import com.firefighters.game.GamePhase;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.GameSetupService;
import java.util.UUID;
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
class GameServiceIntegrationTest {
    @Autowired GameService service;
    @Autowired GameSetupService setups;
    @Autowired GameRepository games;
    @Autowired AccountRepository accounts;
    @Autowired JsonMapper json;

    @Test
    void createsDefaultGameThenReadsSafeRepresentationsWithoutChangingStoredState() {
        String owner = owner();
        long count = games.count();
        assertFailure(() -> service.current(owner), Reason.NOT_FOUND);
        assertThat(games.count()).isEqualTo(count);
        var created = service.create(owner, null);
        assertThat(created.core()).isEqualTo(new GameSettings("Battle with Fire", 1, 1, 0,
            AiPolicy.AUTOFILL, 5, GameMode.FAMILY, Difficulty.ADVANCED, true));
        assertThat(created.ownerId()).isEqualTo(owner);
        assertThat(created.phase()).isEqualTo(GamePhase.SETUP);
        assertThat(created.available()).isZero();
        var stored = games.findById(created.id()).orElseThrow();
        String before = json.writeValueAsString(stored);

        assertThat(service.current(owner)).isEqualTo(created);
        assertThat(service.summary(owner, created.id())).isEqualTo(created);
        var setup = setups.setup(owner, created.id());
        assertThat(setup.version()).isEqualTo(stored.version());
        assertThat(setup.config().core()).isEqualTo(created.core());
        assertThat(setup.config().options().getSetup().getExplosions()).isNull();
        assertThat(setup.config().options().getGameplay().getAp()).isNull();

        var summaryJson = json.readTree(json.writeValueAsString(created));
        assertThat(summaryJson.size()).isEqualTo(13);
        assertThat(summaryJson.path("name").asText()).isEqualTo(created.core().name());
        assertThat(summaryJson.path("phase").asText()).isEqualTo("setup");
        assertThat(summaryJson.has("core")).isFalse();
        assertThat(summaryJson.has("config")).isFalse();
        assertThat(summaryJson.has("activeOwnerId")).isFalse();
        var setupJson = json.readTree(json.writeValueAsString(setup));
        assertThat(setupJson.size()).isEqualTo(3);
        assertThat(setupJson.path("version").asLong()).isEqualTo(stored.version());
        assertThat(setupJson.path("core").has("version")).isFalse();
        setup.config().options().getSetup().setExplosions(99);
        assertThat(json.writeValueAsString(games.findById(created.id()).orElseThrow())).isEqualTo(before);
        assertThat(games.count()).isEqualTo(count + 1);
    }

    @Test
    void acceptsBaseSettingsWhileDerivingHumanOccupancyAndReportsInputAndOwnershipFailures() {
        String owner = owner();
        var settings = new GameSettings("Záchranáři", 4, 99, 1, AiPolicy.AUTOFILL,
            5, GameMode.REGULAR, null, false);
        var created = service.create(owner, settings);
        assertThat(created.core().humans()).isEqualTo(1);
        assertThat(created.core().name()).isEqualTo(settings.name());
        assertThat(created.core().randomRoles()).isFalse();
        assertThat(created.core().difficulty()).isEqualTo(Difficulty.HERO);
        assertThat(created.available()).isEqualTo(2);
        assertThat(setups.setup(owner, created.id()).config().options().getSetup().getRoles()).isNull();
        assertFailure(() -> service.create(owner, null), Reason.CONFLICT);

        String invalidOwner = owner();
        var invalid = new GameSettings(null, 0, 1, 0, AiPolicy.AUTOFILL,
            5, GameMode.FAMILY, Difficulty.FAMILY, true);
        assertThatThrownBy(() -> service.create(invalidOwner, invalid)).isInstanceOfSatisfying(GameException.class, error -> {
            assertThat(error.reason()).isEqualTo(Reason.INVALID_INPUT);
            assertThat(error.error().code()).isEqualTo("game.invalidSettings");
            assertThat(error.error().issues()).extracting(issue -> issue.field()).contains("core.players");
            var body = json.readTree(json.writeValueAsString(error.error()));
            assertThat(body.size()).isEqualTo(3);
            assertThat(body.path("issues").isArray()).isTrue();
        });
        assertThat(games.findByActiveOwnerId(invalidOwner)).isEmpty();
    }

    @Test
    void enforcesReadOwnershipAndExcludesTerminalGamesFromCurrentLookup() {
        String owner = owner();
        String other = owner();
        String id = service.create(owner, null).id();
        assertFailure(() -> service.summary(other, id), Reason.FORBIDDEN);
        assertFailure(() -> setups.setup(other, id), Reason.FORBIDDEN);
        var advertised = games.save(games.findById(id).orElseThrow().withPhase(GamePhase.ADVERTISED));
        assertThat(service.summary(other, id).phase()).isEqualTo(GamePhase.ADVERTISED);
        assertFailure(() -> setups.setup(other, id), Reason.FORBIDDEN);
        games.save(advertised.withPhase(GamePhase.TERMINATED));
        assertThat(service.summary(owner, id).phase()).isEqualTo(GamePhase.TERMINATED);
        assertThat(setups.setup(owner, id).config().core()).isEqualTo(setups.defaults(GameMode.FAMILY, null).core());
        assertFailure(() -> service.current(owner), Reason.NOT_FOUND);
        assertFailure(() -> service.summary(other, id), Reason.FORBIDDEN);
        assertFailure(() -> service.summary(owner, UUID.randomUUID().toString()), Reason.NOT_FOUND);
        assertFailure(() -> setups.setup("", id), Reason.INVALID_INPUT);
    }

    private static void assertFailure(Runnable action, Reason reason) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(GameException.class,
            error -> assertThat(error.reason()).isEqualTo(reason));
    }

    private String owner() {
        String username = "facade_" + UUID.randomUUID().toString().substring(0, 12);
        return accounts.save(Account.pending(username, "test-hash", username + "@example.test").confirmEmail()).username();
    }
}
