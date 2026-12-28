package com.firefighters.game.dao;

import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.game.GamePhase;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.RuleOptions;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GamePersistenceIntegrationTest {
    @Autowired GameRepository games;
    @Autowired AccountRepository accounts;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void roundTripsEveryFieldAndUpdatesQueryableProjectionsWithoutResolvingStoredOverrides() {
        var options = new RuleOptions();
        options.getSetup().setRoles(List.of("medic", "driver", "commander"))
            .setHazardCount(7).setExplosions(0).setHotspotCount(9).setReserveHotSpots(12);
        options.getGameplay().setSpecialists(true).setSwitching(false).setTreatment(true)
            .setVehicles(true).setTransport(false).setCannon(true).setClearSector(false)
            .setHazards(false).setHotSpots(true).setLoseSavedAp(false).setAp(0);
        var core = new GameSettings("Záchranáři 🚒", 3, 1, 1, AiPolicy.STRICT,
            3, GameMode.REGULAR, Difficulty.HERO, false);
        var saved = games.save(Game.setup(owner(), new GameConfig(core, options)));
        // Existing schema-1 documents retain core in JSON; SQL is now the sole source of settings.
        var legacyConfig = json.createObjectNode();
        legacyConfig.set("core", json.valueToTree(core));
        legacyConfig.set("options", json.valueToTree(options));
        var legacy = json.createObjectNode().put("schema", 1);
        legacy.set("configuration", legacyConfig);
        jdbc.update("UPDATE games SET config = ? WHERE id = ?", json.writeValueAsBytes(legacy), saved.id());
        var loaded = games.findById(saved.id()).orElseThrow();

        assertThat(loaded).usingRecursiveComparison().isEqualTo(saved);
        assertThat(loaded.config().core()).isEqualTo(core);
        assertThat(json.writeValueAsString(loaded.config().options())).isEqualTo(json.writeValueAsString(options));
        assertThat(loaded.core()).isEqualTo(core);
        assertThat(loaded.specialists()).isTrue();
        assertThat(loaded.available()).isEqualTo(1);
        assertThat(loaded.version()).isZero();
        assertThat(loaded.createdAt()).isNotNull();
        var document = json.readTree(jdbc.queryForObject("SELECT config FROM games WHERE id = ?", byte[].class, saved.id()));
        assertThat(document.path("schema").asInt()).isEqualTo(1);

        var replacement = new RuleOptions();
        replacement.getSetup().setRoles(List.of()).setHotspotCount(0);
        replacement.getGameplay().setTreatment(false).setSpecialists(false);
        var changedCore = new GameSettings("Family draft", 4, 2, 1, AiPolicy.REPLACE,
            5, GameMode.FAMILY, Difficulty.FAMILY, true);
        var updated = games.save(loaded.withConfiguration(new GameConfig(changedCore, replacement))
            .withPhase(GamePhase.ADVERTISED));
        var reloaded = games.findById(updated.id()).orElseThrow();
        assertThat(reloaded).usingRecursiveComparison().isEqualTo(updated);
        assertThat(reloaded.core()).isEqualTo(changedCore);
        assertThat(reloaded.specialists()).isFalse();
        assertThat(reloaded.available()).isEqualTo(2);
        assertThat(reloaded.version()).isEqualTo(1L);
        var upgraded = json.readTree(jdbc.queryForObject("SELECT config FROM games WHERE id = ?", byte[].class, saved.id()));
        assertThat(upgraded.path("schema").asInt()).isEqualTo(2);
        assertThat(upgraded.size()).isEqualTo(2);
        assertThat(upgraded.path("options").isObject()).isTrue();
        assertThat(upgraded.has("core")).isFalse();
        assertThat(reloaded.createdAt()).isEqualTo(loaded.createdAt());
        assertThat(reloaded.updatedAt()).isAfterOrEqualTo(loaded.updatedAt());
        assertThat(reloaded.config().options().getSetup().getRoles()).isEmpty();
        assertThat(reloaded.config().options().getSetup().getHotspotCount()).isZero();
        assertThat(reloaded.config().options().getSetup().getExplosions()).isNull();
        assertThat(reloaded.config().options().getGameplay().getAp()).isNull();
        assertThat(games.findActiveByOwnerId(saved.ownerId()).orElseThrow().id()).isEqualTo(saved.id());
        assertThat(games.findByPhaseAndAvailableGreaterThan(GamePhase.ADVERTISED, 0))
            .extracting(Game::id).contains(saved.id());
    }

    @Test
    void enforcesSingleActiveOwnerAndStaleWritesWhileRetainingTerminalHistoryAndRollback() {
        String owner = owner();
        var original = games.save(Game.setup(owner, new GameConfig()));
        assertThatThrownBy(() -> games.save(Game.setup(owner, new GameConfig())))
            .hasRootCauseInstanceOf(SQLException.class);
        var terminal = games.save(original.withPhase(GamePhase.ABANDONED));
        assertThatThrownBy(() -> games.save(original.withPhase(GamePhase.ADVERTISED)))
            .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(games.findActiveByOwnerId(owner)).isEmpty();
        assertThat(games.findById(terminal.id()).orElseThrow().phase()).isEqualTo(GamePhase.ABANDONED);

        // Several terminal games are allowed for one owner, but not another active game.
        games.save(Game.setup(owner, new GameConfig()).withPhase(GamePhase.TERMINATED));
        var next = games.save(Game.setup(owner, new GameConfig()));
        assertThat(next.id()).isNotEqualTo(terminal.id());
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            games.save(next.withPhase(GamePhase.ADVERTISED));
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class).hasMessage("rollback");
        var unchanged = games.findById(next.id()).orElseThrow();
        assertThat(unchanged.phase()).isEqualTo(GamePhase.SETUP);
        assertThat(unchanged.version()).isEqualTo(next.version());
        assertThat(games.findActiveByOwnerId(owner).orElseThrow().id()).isEqualTo(next.id());
    }

    private String owner() {
        String username = "game_" + UUID.randomUUID().toString().substring(0, 12);
        return accounts.save(Account.pending(username, "test-hash", username + "@example.test")).username();
    }
}
