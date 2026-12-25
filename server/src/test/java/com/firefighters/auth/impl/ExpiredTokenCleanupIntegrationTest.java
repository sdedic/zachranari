package com.firefighters.auth.impl;

import com.firefighters.auth.impl.ExpiredTokenCleanup;
import com.firefighters.dao.auth.Account;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.AccountToken;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.signup.RegistrationEmail;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Transactional
class ExpiredTokenCleanupIntegrationTest {
    @Autowired ExpiredTokenCleanup cleanup;
    @Autowired AccountRepository accounts;
    @Autowired AccountTokenRepository tokens;
    @Autowired RegistrationEmailRepository emails;
    @Autowired JdbcAggregateOperations aggregates;

    @ParameterizedTest
    @EnumSource(TokenPurpose.class)
    void removesExpiredTokensAndEmailsWhilePreservingActiveTokensAndCooldowns(TokenPurpose purpose) {
        String username = "cleanup_" + UUID.randomUUID().toString().substring(0, 8);
        String address = username + "@example.test";
        accounts.save(Account.pending(username, "unused-hash", address));
        var now = Instant.now();
        var expired = insertToken(username, address, purpose, now.minusSeconds(60), now.minusSeconds(120));
        var active = insertToken(username, address, purpose, now.plusSeconds(600), now.minusSeconds(120));
        var coolingDown = insertToken(username, address, purpose, now.minusSeconds(60), now.plusSeconds(600));
        var expiredEmail = emails.save(RegistrationEmail.pending(username, address, "EXPIREDCOD",
            expired.tokenHash(), expired.expiresAt(), purpose));
        var activeEmail = emails.save(RegistrationEmail.pending(username, address, "ACTIVECODE",
            active.tokenHash(), active.expiresAt(), purpose));
        var coolingDownEmail = emails.save(RegistrationEmail.pending(username, address, "EXPIREDCOD",
            coolingDown.tokenHash(), coolingDown.expiresAt(), purpose));

        cleanup.cleanup();

        assertThat(tokens.existsById(expired.tokenHash())).isFalse();
        assertThat(tokens.existsById(active.tokenHash())).isTrue();
        assertThat(tokens.existsById(coolingDown.tokenHash())).isTrue();
        assertThat(emails.existsById(expiredEmail.id())).isFalse();
        assertThat(emails.existsById(coolingDownEmail.id())).isFalse();
        assertThat(emails.existsById(activeEmail.id())).isTrue();
        // A later run remains safe when the previous run already removed expired rows.
        cleanup.cleanup();
        assertThat(tokens.existsById(active.tokenHash())).isTrue();
        assertThat(tokens.existsById(coolingDown.tokenHash())).isTrue();
    }

    private AccountToken insertToken(String username, String address, TokenPurpose purpose,
            Instant expiresAt, Instant resendAvailableAt) {
        return aggregates.insert(new AccountToken(UUID.randomUUID().toString(), username, purpose, address,
            Instant.now().minusSeconds(300), expiresAt, resendAvailableAt));
    }
}
