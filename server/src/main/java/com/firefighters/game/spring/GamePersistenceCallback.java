package com.firefighters.game.spring;

import com.firefighters.game.dao.Game;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.RuleOptions;
import com.firefighters.setup.RuleOptionsResolver;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.data.relational.core.mapping.event.BeforeConvertCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Validates saved games and derives SQL projections, timestamps, and active ownership atomically. */
@Component
public class GamePersistenceCallback implements BeforeConvertCallback<Game> {
    private final RuleOptionsResolver rules;
    private final JdbcTemplate jdbc;

    /** Uses public setup rules and the current transaction's JDBC connection. */
    public GamePersistenceCallback(RuleOptionsResolver rules, JdbcTemplate jdbc) {
        this.rules = rules;
        this.jdbc = jdbc;
    }

    /**
     * Prepares one aggregate write without mutating its overrides.
     * @throws IllegalArgumentException if configuration is invalid or an existing owner is changed
     */
    @Override public Game onBeforeConvert(Game game) {
        var violations = rules.validate(game.config());
        if (!violations.isEmpty()) throw new IllegalArgumentException("Invalid game configuration: " + violations);
        var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var createdAt = now;
        if (game.version() != null) {
            var existing = jdbc.query("SELECT owner_id, created_at FROM games WHERE id = ?",
                (rs, row) -> new Owner(rs.getString("owner_id"), rs.getTimestamp("created_at").toInstant()), game.id());
            if (!existing.isEmpty()) {
                var owner = existing.getFirst();
                if (!owner.id().equals(game.ownerId())) throw new IllegalArgumentException("Game owner is immutable");
                createdAt = owner.createdAt();
            }
        }
        var config = new GameConfig(null, game.config().core(), new RuleOptions(game.config().options()));
        var effective = rules.resolve(config);
        return new Game(game.id(), game.ownerId(), game.phase(), createdAt, now, game.version(),
            game.phase().active() ? game.ownerId() : null, config.core(),
            Boolean.TRUE.equals(effective.getGameplay().getSpecialists()), rules.capacity(config.core()).available(), config);
    }

    private record Owner(String id, Instant createdAt) {}
}
