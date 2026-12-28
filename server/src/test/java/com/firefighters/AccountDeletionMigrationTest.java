package com.firefighters;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountDeletionMigrationTest {
    @ParameterizedTest
    @ValueSource(strings = {"", ";MODE=PostgreSQL"})
    void upgradesWithoutDataLossAndCascadesOnlyDeletedAccount(String mode) throws Exception {
        verifyCascade("jdbc:h2:mem:account-deletion-" + UUID.randomUUID() + mode, "sa", "");
    }

    private static void verifyCascade(String url, String user, String password) throws Exception {
        try (var connection = DriverManager.getConnection(url, user, password);
             var sql = connection.createStatement()) {
            Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(url, user, password).target("5").load().migrate();
            for (String username : List.of("removed", "retained")) {
                sql.executeUpdate("INSERT INTO accounts (username, password_hash) VALUES ('" + username + "', 'hash')");
                sql.executeUpdate("INSERT INTO account_profiles (username, title) VALUES ('" + username + "', 'Captain')");
                sql.executeUpdate("INSERT INTO persistent_logins (username, series, token, last_used) VALUES ('"
                    + username + "', '" + username + "', 'remember-me', CURRENT_TIMESTAMP)");
                sql.executeUpdate("""
                    INSERT INTO account_tokens
                        (username, token_hash, purpose, target_email, issued_at, expires_at, resend_available_at)
                    VALUES ('%s', '%s', 'EMAIL_VERIFICATION', 'player@example.test',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """.formatted(username, username));
                // Multiple queued deliveries must all be removed by the cascade.
                for (int i = 0; i < 2; i++) {
                    sql.executeUpdate("""
                        INSERT INTO email_confirmations_outbox
                            (id, username, email, token, token_hash, expires_at, available_at, lease_until)
                        VALUES ('%s', '%s', 'player@example.test', 'ABCD234567', 'hash',
                            CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                        """.formatted(username + i, username));
                }
            }
            var tables = List.of("accounts", "account_profiles", "persistent_logins", "account_tokens", "email_confirmations_outbox");
            var before = new ArrayList<List<Map<String, Object>>>();
            for (String table : tables) before.add(rows(connection, table));

            var flyway = Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(url, user, password).load();
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(3);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("8");
            for (int i = 0; i < tables.size(); i++) {
                assertThat(rows(connection, tables.get(i))).containsExactlyInAnyOrderElementsOf(before.get(i));
            }
            assertThat(sql.executeUpdate("DELETE FROM accounts WHERE username = 'removed'")).isEqualTo(1);
            for (String table : tables) {
                var expected = before.get(tables.indexOf(table)).stream()
                    .filter(row -> "retained".equals(row.get("username"))).toList();
                assertThat(rows(connection, table)).containsExactlyInAnyOrderElementsOf(expected);
            }
            // Replacing the constraints must retain referential integrity.
            assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO account_profiles (username) VALUES ('missing')"))
                .isInstanceOf(SQLException.class);
            assertThat(flyway.migrate().migrationsExecuted).isZero();
        }
    }

    private static List<Map<String, Object>> rows(Connection connection, String table) throws Exception {
        var rows = new ArrayList<Map<String, Object>>();
        try (var sql = connection.createStatement(); var result = sql.executeQuery("SELECT * FROM " + table)) {
            while (result.next()) {
                var row = new HashMap<String, Object>();
                for (int column = 1; column <= result.getMetaData().getColumnCount(); column++) {
                    row.put(result.getMetaData().getColumnName(column).toLowerCase(Locale.ROOT), result.getObject(column));
                }
                rows.add(row);
            }
        }
        return rows;
    }
}
