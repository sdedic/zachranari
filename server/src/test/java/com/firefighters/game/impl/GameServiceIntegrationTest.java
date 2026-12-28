package com.firefighters.game.impl;

import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.game.GameException;
import com.firefighters.game.GameException.Reason;
import com.firefighters.game.GameService;
import com.firefighters.game.GamePhase;
import com.firefighters.game.GameSummary;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.GameSetupService;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"firefighters.setup.modes.regular.default-difficulty=HERO",
        "firefighters.setup.modes.family.default-difficulty=ADVANCED"})
@ActiveProfiles("test")
class GameServiceIntegrationTest {
    @Autowired GameService service;
    @MockitoSpyBean GameSetupService setups;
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
        assertThat(summaryJson.size()).isEqualTo(15);
        assertThat(summaryJson.path("createdAt").asText()).isEqualTo(stored.createdAt().toString());
        assertThat(summaryJson.path("updatedAt").asText()).isEqualTo(stored.updatedAt().toString());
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
        assertThatThrownBy(() -> service.create(owner, null)).isInstanceOfSatisfying(GameException.class, error -> {
            assertThat(error.reason()).isEqualTo(Reason.CONFLICT);
            assertThat(error.data()).isEqualTo(created);
        });

        String invalidOwner = owner();
        var invalid = new GameSettings(null, 0, 1, 0, AiPolicy.AUTOFILL,
            5, GameMode.FAMILY, Difficulty.FAMILY, true);
        assertThatThrownBy(() -> service.create(invalidOwner, invalid)).isInstanceOfSatisfying(GameException.class, error -> {
            assertThat(error.reason()).isEqualTo(Reason.INVALID_INPUT);
            assertThat(error.data()).isNull();
            assertThat(error.error().code()).isEqualTo("game.invalidSettings");
            assertThat(error.error().issues()).extracting(issue -> issue.field()).contains("core.players");
            var body = json.readTree(json.writeValueAsString(error.error()));
            assertThat(body.size()).isEqualTo(3);
            assertThat(body.path("issues").isArray()).isTrue();
        });
        assertThat(games.findActiveByOwnerId(invalidOwner)).isEmpty();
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

    @Test
    void concurrentCreationReturnsOneWinnerAndOneOwnershipConflict() throws Exception {
        String owner = owner();
        var readyToInsert = new CyclicBarrier(2);
        doAnswer(call -> {
            var config = call.callRealMethod();
            // Both callers have passed the advisory owner lookup before either can insert.
            readyToInsert.await(5, TimeUnit.SECONDS);
            return config;
        }).when(setups).initialConfiguration(isNull());

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> createOutcome(owner));
            var second = executor.submit(() -> createOutcome(owner));
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder("created", "game.activeOwnership");
        }
        assertThat(games.findAll()).filteredOn(game -> game.ownerId().equals(owner)).hasSize(1);
        var winner = games.findActiveByOwnerId(owner).orElseThrow();
        assertThat(service.current(owner).id()).isEqualTo(winner.id());
        assertThat(setups.setup(owner, winner.id()).config().core().humans()).isEqualTo(1);
    }

    @Test
    void unrelatedDatabaseFailureIsNotReportedAsAnOwnershipConflict() {
        String missingAccount = "absent_" + UUID.randomUUID().toString().substring(0, 12);
        assertThatThrownBy(() -> service.create(missingAccount, null))
            .isNotInstanceOf(GameException.class).hasRootCauseInstanceOf(SQLException.class);
        assertThat(games.findActiveByOwnerId(missingAccount)).isEmpty();
        String validOwner = owner();
        assertThat(service.create(validOwner, null).ownerId()).isEqualTo(validOwner);
    }

    private String createOutcome(String owner) {
        try {
            service.create(owner, null);
            return "created";
        } catch (GameException failure) {
            assertThat(failure.reason()).isEqualTo(Reason.CONFLICT);
            assertThat(failure.error().issues()).isEmpty();
            assertThat(failure.data()).isInstanceOfSatisfying(GameSummary.class,
                summary -> assertThat(summary).isEqualTo(service.current(owner)));
            return failure.error().code();
        }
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
