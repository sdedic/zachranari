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
import com.firefighters.setup.GameConfig;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
    @Autowired JdbcTemplate jdbc;

    @Test
    void createsDefaultGameThenReadsSummaryAndSetup() {
        String owner = owner();
        assertFailure(() -> service.current(owner), Reason.NOT_FOUND);
        String missing = UUID.randomUUID().toString();
        assertFailure(() -> service.summary(owner, missing), Reason.NOT_FOUND);
        assertFailure(() -> setups.setup(owner, missing), Reason.NOT_FOUND);
        var created = service.create(owner, null);
        assertThat(created.core()).isEqualTo(new GameSettings("Battle with Fire", 1, 1, 0,
            AiPolicy.AUTOFILL, 5, GameMode.FAMILY, Difficulty.ADVANCED, true));
        assertThat(created.ownerId()).isEqualTo(owner);
        assertThat(created.phase()).isEqualTo(GamePhase.SETUP);
        assertThat(created.available()).isZero();
        var stored = games.findById(created.id()).orElseThrow();

        assertThat(service.current(owner)).isEqualTo(created);
        assertThat(service.summary(owner, created.id())).isEqualTo(created);
        var setup = setups.setup(owner, created.id());
        assertThat(setup.version()).isEqualTo(stored.version());
        assertThat(setup.config().core()).isEqualTo(created.core());

        var summaryJson = json.readTree(json.writeValueAsString(created));
        assertThat(summaryJson.size()).isEqualTo(15);
        assertThat(summaryJson.has("options")).isFalse();
        assertThat(summaryJson.path("name").asText()).isEqualTo(created.core().name());
        assertThat(summaryJson.path("phase").asText()).isEqualTo("setup");
        var setupJson = json.readTree(json.writeValueAsString(setup));
        assertThat(setupJson.size()).isEqualTo(3);
        assertThat(setupJson.path("version").asLong()).isEqualTo(stored.version());
    }

    @Test
    void acceptsBaseSettingsWhileDerivingHumanOccupancyAndReportsInputAndOwnershipFailures() {
        String owner = owner();
        var settings = new GameSettings("Záchranáři", 4, 99, 1, AiPolicy.AUTOFILL,
            5, GameMode.REGULAR, null, false);
        var created = service.create(owner, settings);
        assertThat(created.core().humans()).isEqualTo(1);
        assertThat(created.core().name()).isEqualTo(settings.name());
        assertThat(created.core().difficulty()).isEqualTo(Difficulty.HERO);
        assertThatThrownBy(() -> service.create(owner, null)).isInstanceOfSatisfying(GameException.class, error -> {
            assertThat(error.reason()).isEqualTo(Reason.CONFLICT);
            assertThat(error.data()).isEqualTo(created);
        });

        String invalidOwner = owner();
        var invalid = new GameSettings(null, 0, 1, 0, AiPolicy.AUTOFILL,
            5, GameMode.FAMILY, Difficulty.FAMILY, true);
        assertThatThrownBy(() -> service.create(invalidOwner, invalid)).isInstanceOfSatisfying(GameException.class, error -> {
            assertThat(error.reason()).isEqualTo(Reason.INVALID_INPUT);
            assertThat(error.error().code()).isEqualTo("game.invalidSettings");
            assertThat(error.error().issues()).extracting(issue -> issue.field()).contains("core.players");
        });
        assertThat(games.findActiveByOwnerId(invalidOwner)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(GamePhase.class)
    void readsRetainedPhasesWithOwnerOnlyOverridesAndNoStorageChanges(GamePhase phase) {
        String owner = owner();
        String other = owner();
        var created = service.create(owner, new GameSettings("Read snapshot", 4, 1, 1,
            AiPolicy.AUTOFILL, 5, GameMode.FAMILY, Difficulty.ADVANCED, false));
        var draft = games.findById(created.id()).orElseThrow();
        var options = draft.options();
        options.getSetup().setExplosions(0);
        var stored = games.save(draft.withConfiguration(new GameConfig(draft.core(), options)).withPhase(phase));
        byte[] before = jdbc.queryForObject("SELECT config FROM games WHERE id = ?", byte[].class, stored.id());

        var summary = service.summary(owner, stored.id());
        assertThat(summary).isEqualTo(stored.summary());
        assertThat(summary.available()).isEqualTo(2);
        if (phase == GamePhase.TERMINATED || phase == GamePhase.ABANDONED) {
            assertFailure(() -> service.current(owner), Reason.NOT_FOUND);
        } else {
            assertThat(service.current(owner)).isEqualTo(summary);
        }
        if (phase == GamePhase.ADVERTISED) {
            assertThat(service.summary(other, stored.id())).isEqualTo(summary);
        } else {
            assertFailure(() -> service.summary(other, stored.id()), Reason.FORBIDDEN);
        }
        assertFailure(() -> setups.setup(other, stored.id()), Reason.FORBIDDEN);

        var setup = setups.setup(owner, stored.id());
        assertThat(setup.version()).isEqualTo(stored.version());
        assertThat(setup.config().core()).isEqualTo(stored.core());
        assertThat(setup.config().options().getSetup().getExplosions()).isZero();
        assertThat(setup.config().options().getGameplay().getAp()).isNull();
        var after = games.findById(stored.id()).orElseThrow();
        assertThat(after.version()).isEqualTo(stored.version());
        assertThat(after.summary()).isEqualTo(stored.summary());
        assertThat(jdbc.queryForObject("SELECT config FROM games WHERE id = ?", byte[].class, stored.id()))
            .isEqualTo(before);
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
