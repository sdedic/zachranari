package com.firefighters.auth.dao;

import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.spring.RepositoryPersistentTokenStore;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RepositorySchemaIntegrationTest {
    private static final String URL = "jdbc:h2:mem:repository-schema;DB_CLOSE_DELAY=-1";
    @Autowired AccountRepository accounts;
    @Autowired RepositoryPersistentTokenStore tokens;

    @DynamicPropertySource
    static void seedDatabase(DynamicPropertyRegistry properties) throws Exception {
        Flyway.configure().locations("classpath:db/migration", "classpath:db/vendor/h2").dataSource(URL, "sa", "").load().migrate();
        // Omit version columns to verify the schema defaults work with mapped repositories.
        try (var connection = DriverManager.getConnection(URL, "sa", ""); var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO accounts (username, password_hash, email, email_verified, proposed_email, email_confirmation_attempts) VALUES ('seeded_account', 'existing-hash', 'existing@example.test', FALSE, 'existing@example.test', 2)");
            sql.executeUpdate("INSERT INTO persistent_logins (username, series, token, last_used) VALUES ('seeded_account', 'existing-series', 'existing-token', CURRENT_TIMESTAMP)");
        }
        properties.add("spring.datasource.url", () -> URL);
    }

    @Test
    void readsAndUpdatesSeededAccountsCodesAndRememberedLogins() {
        var account = accounts.findById("seeded_account").orElseThrow();
        assertThat(account.version()).isZero();
        assertThat(account.passwordHash()).isEqualTo("existing-hash");
        assertThat(account.createdAt()).isNotNull();
        var confirmed = accounts.save(account.confirmEmail());
        assertThat(confirmed.version()).isEqualTo(1L);
        assertThat(accounts.findById(account.username()).orElseThrow().createdAt()).isEqualTo(account.createdAt());

        assertThat(account.emailConfirmationAttempts()).isEqualTo(2);
        assertThat(account.proposedEmail()).isEqualTo("existing@example.test");
        assertThat(account.passwordAttempts()).isZero();
        assertThat(account.passwordLockoutUntil()).isNull();

        var token = tokens.getTokenForSeries("existing-series");
        assertThat(token.getTokenValue()).isEqualTo("existing-token");
        tokens.updateToken(token.getSeries(), "rotated", token.getDate());
        assertThat(tokens.getTokenForSeries(token.getSeries()).getTokenValue()).isEqualTo("rotated");
        tokens.removeUserTokens(account.username());
        assertThat(tokens.getTokenForSeries(token.getSeries())).isNull();
    }
}
