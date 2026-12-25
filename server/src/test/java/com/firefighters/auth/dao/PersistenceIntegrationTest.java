package com.firefighters.auth.dao;

import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.dao.PersistentLoginRepository;
import com.firefighters.auth.spring.RepositoryPersistentTokenStore;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PersistenceIntegrationTest {
    @Autowired AccountRepository accounts;
    @Autowired PersistentLoginRepository tokens;
    @Autowired RepositoryPersistentTokenStore tokenStore;
    @Autowired PlatformTransactionManager transactions;

    private Account newAccount() {
        String username = "repo_" + UUID.randomUUID().toString().substring(0, 8);
        return accounts.save(Account.pending(username, "test-hash", username + "@example.test"));
    }

    @Test
    void ordinaryLookupDoesNotWaitForAnExplicitAccountWriteLock() throws Exception {
        var account = newAccount();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var holding = executor.submit(() -> new TransactionTemplate(transactions).execute(transaction -> {
                var found = accounts.findForUpdateByUsername(account.username()).orElseThrow();
                locked.countDown();
                try {
                    assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                return found;
            }));
            try {
                assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
                var reading = executor.submit(() -> accounts.findByUsername(account.username()).orElseThrow());
                assertThat(reading.get(1, TimeUnit.SECONDS).username()).isEqualTo(account.username());
            } finally {
                release.countDown();
            }
            assertThat(holding.get(5, TimeUnit.SECONDS).username()).isEqualTo(account.username());
        }
    }

    @Test
    void assignedIdsInsertThenUpdateWithoutLosingTheDatabaseCreationTime() {
        var inserted = newAccount();
        assertThat(inserted.version()).isZero();
        var loaded = accounts.findById(inserted.username()).orElseThrow();
        assertThat(loaded.createdAt()).isNotNull();
        var confirmed = accounts.save(loaded.confirmEmail());
        assertThat(confirmed.version()).isEqualTo(1L);
        var reloaded = accounts.findById(inserted.username()).orElseThrow();
        assertThat(reloaded.emailVerified()).isTrue();
        assertThat(reloaded.createdAt()).isEqualTo(loaded.createdAt());
    }

    @Test
    void staleAccountWritesCannotOverwriteNewerState() {
        var account = newAccount();
        accounts.save(account.confirmEmail());
        assertThatThrownBy(() -> accounts.save(account))
            .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(accounts.findById(account.username()).orElseThrow().emailVerified()).isTrue();

    }

    @Test
    void tokenAdapterRotatesTokensAndRevokesOnlyTheRequestedUsersSeries() {
        var account = newAccount();
        var other = newAccount();
        var issuedAt = Date.from(Instant.parse("2026-01-01T10:00:00Z"));
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        String unrelated = UUID.randomUUID().toString();
        tokenStore.createNewToken(new PersistentRememberMeToken(account.username(), first, "initial", issuedAt));
        tokenStore.createNewToken(new PersistentRememberMeToken(account.username(), second, "second", issuedAt));
        tokenStore.createNewToken(new PersistentRememberMeToken(other.username(), unrelated, "unrelated", issuedAt));
        var refreshedAt = Date.from(issuedAt.toInstant().plusSeconds(10));
        tokenStore.updateToken(first, "rotated", refreshedAt);
        var restored = tokenStore.getTokenForSeries(first);
        assertThat(restored.getTokenValue()).isEqualTo("rotated");
        assertThat(restored.getDate()).isEqualTo(refreshedAt);
        assertThat(tokens.findById(first).orElseThrow().version()).isEqualTo(1L);
        tokenStore.updateToken("missing-series", "unused", refreshedAt);
        assertThat(tokenStore.getTokenForSeries("missing-series")).isNull();

        tokenStore.removeUserTokens(account.username());
        assertThat(tokenStore.getTokenForSeries(first)).isNull();
        assertThat(tokenStore.getTokenForSeries(second)).isNull();
        assertThat(tokenStore.getTokenForSeries(unrelated).getUsername()).isEqualTo(other.username());
    }
}
