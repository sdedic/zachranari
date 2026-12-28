package com.firefighters;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class InitialSchemaMigrationTest {
    @ParameterizedTest
    @ValueSource(strings = {"", ";MODE=PostgreSQL"})
    void upgradesExistingCodesAndQueuedEmailsWithoutLosingTheirState(String mode) throws Exception {
        String url = "jdbc:h2:mem:upgrade-" + UUID.randomUUID() + mode;
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(url, "sa", "").target("1").load().migrate();
            sql.executeUpdate("INSERT INTO accounts (username, password_hash, email) VALUES ('pending_player', 'password-hash', 'pending@example.test')");
            sql.executeUpdate("""
                INSERT INTO email_confirmations (username, token_hash, expires_at, resend_available_at, attempts, version)
                VALUES ('pending_player', 'existing-hash', TIMESTAMP '2026-12-10 12:00:00', CURRENT_TIMESTAMP, 2, 4)
                """);
            sql.executeUpdate("""
                INSERT INTO email_confirmations_outbox
                    (id, username, email, token, token_hash, expires_at, available_at, lease_until, lease_owner, attempts, version)
                VALUES ('old-job', 'pending_player', 'pending@example.test', 'ABCD234567', 'existing-hash',
                    TIMESTAMP '2026-12-10 12:00:00', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'worker-owner', 3, 5)
                """);

            assertThat(Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(url, "sa", "").load().migrate().migrationsExecuted).isEqualTo(7);
            try (var profile = sql.executeQuery("SELECT username, title FROM account_profiles")) {
                assertThat(profile.next()).isTrue();
                assertThat(profile.getString("username")).isEqualTo("pending_player");
                assertThat(profile.getString("title")).isEmpty();
                assertThat(profile.next()).isFalse();
            }
            try (var code = sql.executeQuery("SELECT * FROM account_tokens")) {
                assertThat(code.next()).isTrue();
                assertThat(code.getString("token_hash")).isEqualTo("existing-hash");
                assertThat(code.getString("username")).isEqualTo("pending_player");
                assertThat(code.getTimestamp("expires_at").toLocalDateTime()).isEqualTo("2026-12-10T12:00:00");
                assertThat(code.getMetaData().getColumnCount()).isEqualTo(7);
                assertThat(code.next()).isFalse();
            }
            try (var state = sql.executeQuery("SELECT email_confirmation_attempts, proposed_email, password_attempts FROM accounts")) {
                assertThat(state.next()).isTrue();
                assertThat(state.getInt("email_confirmation_attempts")).isEqualTo(2);
                assertThat(state.getString("proposed_email")).isEqualTo("pending@example.test");
                assertThat(state.getInt("password_attempts")).isZero();
            }
            try (var job = sql.executeQuery("SELECT * FROM email_confirmations_outbox")) {
                assertThat(job.next()).isTrue();
                assertThat(job.getString("id")).isEqualTo("old-job");
                assertThat(job.getString("token")).isEqualTo("ABCD234567");
                assertThat(job.getString("lease_owner")).isEqualTo("worker-owner");
                assertThat(job.getInt("attempts")).isEqualTo(3);
                assertThat(job.getLong("version")).isEqualTo(5);
            }
            // A second queued email for this account must now be allowed.
            sql.executeUpdate("""
                INSERT INTO email_confirmations_outbox
                    (id, username, email, token, token_hash, expires_at, available_at, lease_until)
                VALUES ('new-job', 'pending_player', 'pending@example.test', 'ABCD234568', 'new-hash',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
            try (var code = sql.executeQuery("SELECT purpose, target_email, resend_available_at, issued_at FROM account_tokens")) {
                assertThat(code.next()).isTrue();
                assertThat(code.getString("purpose")).isEqualTo("EMAIL_VERIFICATION");
                assertThat(code.getString("target_email")).isEqualTo("pending@example.test");
                assertThat(code.getTimestamp("resend_available_at")).isNotNull();
                assertThat(code.getTimestamp("issued_at")).isNotNull();
            }
        }
    }

    @Test
    void createsCurrentSchemaOnceWithPendingAccountAndOutboxDefaults() throws Exception {
        String url = "jdbc:h2:mem:initial-schema-" + UUID.randomUUID();
        var flyway = Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(url, "sa", "").load();
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(8);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("8");
            sql.executeUpdate("INSERT INTO accounts (username, password_hash, email) VALUES ('new_player', 'hash', 'player@example.test')");
            try (var account = sql.executeQuery("SELECT email_verified, version, created_at FROM accounts")) {
                assertThat(account.next()).isTrue();
                assertThat(account.getBoolean("email_verified")).isFalse();
                assertThat(account.getLong("version")).isZero();
                assertThat(account.getTimestamp("created_at")).isNotNull();
            }
            sql.executeUpdate("""
                INSERT INTO email_confirmations_outbox
                    (id, username, email, token, token_hash, expires_at, available_at, lease_until)
                VALUES ('queued', 'new_player', 'player@example.test', 'ABCD234567', 'code-hash',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
            assertThat(flyway.migrate().migrationsExecuted).isZero();
            try (var job = sql.executeQuery("SELECT attempts, version, lease_owner FROM email_confirmations_outbox")) {
                assertThat(job.next()).isTrue();
                assertThat(job.getInt("attempts")).isZero();
                assertThat(job.getLong("version")).isZero();
                assertThat(job.getString("lease_owner")).isNull();
                assertThat(job.next()).isFalse();
            }
        }
    }
}
