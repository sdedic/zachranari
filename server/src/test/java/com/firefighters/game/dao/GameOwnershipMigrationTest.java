package com.firefighters.game.dao;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameOwnershipMigrationTest {
    private static final byte[] CONFIG = """
        {"schema":1,"configuration":{"core":{"name":"Legacy game","players":3,"humans":1,"aiCount":1,
        "aiPolicy":"AUTOFILL","firefighters":3,"mode":"REGULAR","difficulty":"BASIC","randomRoles":false},
        "options":{"setup":{"roles":["medic","driver","commander"],"explosions":0},"gameplay":{"hazards":false}}}}
        """.getBytes(StandardCharsets.UTF_8);

    @Test
    void upgradesV7DataAndEnforcesOwnershipAcrossPhaseChanges() throws Exception {
        String url = System.getProperty("firefighters.migration.url", "jdbc:h2:mem:game-ownership-" + UUID.randomUUID());
        String user = System.getProperty("firefighters.migration.user", "sa");
        String password = System.getProperty("firefighters.migration.password", "");
        String vendor = url.startsWith("jdbc:postgresql:") ? "postgresql" : "h2";
        // Match the application's pooled datasource for migration and subsequent writes.
        try (var source = new HikariDataSource()) {
            source.setJdbcUrl(url);
            source.setUsername(user);
            source.setPassword(password);
            source.setMaximumPoolSize(4);
            source.setMinimumIdle(0);
            var configuration = Flyway.configure().dataSource(source)
                .locations("classpath:db/migration", "classpath:db/vendor/" + vendor);
            try (var connection = source.getConnection(); var sql = connection.createStatement()) {
                configuration.target("7").load().migrate();
                sql.executeUpdate("INSERT INTO accounts (username, password_hash) VALUES ('legacy_owner', 'test-hash')");
                insert(connection, "old-active", "SETUP", true);
                insert(connection, "old-terminal", "ABANDONED", true);
                Instant createdBefore;
                Instant updatedBefore;
                try (var row = sql.executeQuery("SELECT created_at, updated_at FROM games WHERE id = 'old-active'")) {
                    assertThat(row.next()).isTrue();
                    createdBefore = row.getTimestamp(1).toInstant();
                    updatedBefore = row.getTimestamp(2).toInstant();
                }
                var flyway = configuration.target("latest").load();
                assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
                try (var rows = sql.executeQuery("SELECT * FROM games ORDER BY id")) {
                    int count = 0;
                    while (rows.next()) {
                        assertThat(rows.getString("owner_id")).isEqualTo("legacy_owner");
                        assertThat(rows.getString("name")).isEqualTo("Legacy game");
                        assertThat(rows.getLong("version")).isEqualTo(5);
                        assertThat(rows.getInt("available")).isEqualTo(1);
                        assertThat(rows.getBytes("config")).isEqualTo(CONFIG);
                        assertThat(rows.getTimestamp("created_at").toInstant()).isEqualTo(createdBefore);
                        assertThat(rows.getTimestamp("updated_at").toInstant()).isEqualTo(updatedBefore);
                        count++;
                    }
                    assertThat(count).isEqualTo(2);
                }
                // SETUP and RUNNING conflict with each other, not only with their own phase.
                assertThatThrownBy(() -> insert(connection, "clashing", "RUNNING", false)).isInstanceOf(SQLException.class);
                sql.executeUpdate("UPDATE games SET phase = 'TERMINATED' WHERE id = 'old-active'");
                insert(connection, "new-active", "ADVERTISED", false);
                insert(connection, "more-history", "TERMINATED", false);
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM games WHERE owner_id = 'legacy_owner'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getInt(1)).isEqualTo(4);
                }
                assertThat(flyway.migrate().migrationsExecuted).isZero();
            }
        }
    }

    private static void insert(Connection connection, String id, String phase, boolean v7) throws SQLException {
        String helperColumn = v7 ? ", active_owner_id" : "";
        String helperValue = v7 ? ", ?" : "";
        try (var statement = connection.prepareStatement("""
                INSERT INTO games (id, owner_id, phase, created_at, updated_at, version, name, players, humans,
                    ai_count, ai_policy, firefighters, mode, difficulty, random_roles, specialists, available, config%s)
                VALUES (?, 'legacy_owner', ?, TIMESTAMP '2026-01-01 10:00:00', TIMESTAMP '2026-01-02 10:00:00',
                    5, 'Legacy game', 3, 1, 1, 'AUTOFILL', 3, 'REGULAR', 'BASIC', FALSE, TRUE, 1, ?%s)
                """.formatted(helperColumn, helperValue))) {
            statement.setString(1, id);
            statement.setString(2, phase);
            statement.setBytes(3, CONFIG);
            if (v7) statement.setString(4, phase.equals("SETUP") ? "legacy_owner" : null);
            statement.executeUpdate();
        }
    }
}
