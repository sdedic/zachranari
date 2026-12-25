package com.firefighters.auth.impl.mail;

import com.firefighters.auth.AccountTokenFixtures;
import com.firefighters.auth.AccountException;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.impl.mail.RegistrationEmailQueue;
import com.firefighters.auth.impl.mail.RegistrationEmailWorker;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.Account;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.signup.RegistrationEmail;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import java.time.Instant;
import javax.sql.DataSource;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EmailDeliveryIntegrationTest {
    @Autowired AccountManagement registrations;
    @Autowired RegistrationEmailRepository emails;
    @Autowired AccountTokenRepository codes;
    @Autowired AccountRepository accounts;
    @Autowired RegistrationEmailWorker worker;
    @Autowired RegistrationEmailQueue queue;
    @Autowired PlatformTransactionManager transactions;
    @Autowired DataSource dataSource;
    @MockitoBean JavaMailSender mail;

    @AfterEach
    void clearQueue() { emails.deleteAll(); }

    private String start() {
        String username = "outbox_" + UUID.randomUUID().toString().substring(0, 8);
        registrations.register(username, "correct horse battery", username + "@example.test");
        return username;
    }

    private RegistrationEmail queueAt(Instant availableAt, Instant leaseUntil) {
        String username = "batch_" + UUID.randomUUID().toString().substring(0, 8);
        accounts.save(Account.pending(username, "test-hash", username + "@example.test"));
        return emails.save(new RegistrationEmail(UUID.randomUUID().toString(), username, username + "@example.test",
            "ABCD234567", "code-hash", availableAt.plusSeconds(900), availableAt, leaseUntil, null, 0, TokenPurpose.EMAIL_VERIFICATION, null));
    }

    @Test
    void deliverySelectionIsBoundedOrderedAndExcludesFutureOrLeasedJobs() {
        var now = Instant.parse("2026-12-02T12:00:00Z");
        var eligible = new java.util.ArrayList<RegistrationEmail>();
        for (int age = 0; age < 12; age++) {
            eligible.add(queueAt(now.minusSeconds(age), now));
        }
        queueAt(now.plusSeconds(1), Instant.EPOCH);
        queueAt(now.minusSeconds(30), now.plusSeconds(1));

        var oldestFirst = Sort.by("availableAt").ascending();
        var firstPage = PageRequest.of(0, 10, oldestFirst);
        var firstBatch = emails.findReadyForDelivery(now, firstPage);
        assertThat(firstBatch).extracting(RegistrationEmail::id)
            .containsExactlyElementsOf(eligible.reversed().stream().limit(10).map(RegistrationEmail::id).toList());
        assertThat(emails.findReadyForDelivery(now, PageRequest.of(1, 5, oldestFirst)))
            .extracting(RegistrationEmail::id)
            .containsExactlyElementsOf(eligible.reversed().stream().skip(5).limit(5).map(RegistrationEmail::id).toList());
        assertThat(emails.findReadyForDelivery(now, PageRequest.of(0, 2, oldestFirst.reverse())))
            .extracting(RegistrationEmail::id).containsExactly(eligible.get(0).id(), eligible.get(1).id());
        emails.deleteAll(firstBatch);
        assertThat(emails.findReadyForDelivery(now, firstPage)).extracting(RegistrationEmail::id)
            .containsExactly(eligible.get(1).id(), eligible.getFirst().id());
    }

    @Test
    void rollbackDoesNotLeaveAnEmailThatCouldBeSent() {
        String username = "rollback_" + UUID.randomUUID().toString().substring(0, 8);
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            registrations.register(username, "correct horse battery", username + "@example.test");
            assertThat(emails.findByUsername(username)).hasSize(1);
            transaction.setRollbackOnly();
        });
        assertThat(accounts.existsById(username)).isFalse();
        assertThat(codes.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        assertThat(emails.findByUsername(username)).isEmpty();
        assertThat(worker.deliverPending()).isZero();
        verifyNoInteractions(mail);
    }

    @Test
    void smtpHoldsNeitherATransactionNorAnAccountLockAndOtherWorkersCannotClaimTheLease() throws Exception {
        String username = start();
        verifyNoInteractions(mail);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
            assertThat(TransactionSynchronizationManager.hasResource(dataSource)).isFalse();
            entered.countDown();
            assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(mail).send(any(SimpleMailMessage.class));

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var sending = executor.submit(worker::deliverPending);
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                var reading = executor.submit(() -> new TransactionTemplate(transactions)
                    .execute(transaction -> accounts.findForUpdateByUsername(username).orElseThrow()));
                assertThat(reading.get(1, TimeUnit.SECONDS).username()).isEqualTo(username);
                assertThat(worker.deliverPending()).isZero();
            } finally {
                release.countDown();
            }
            assertThat(sending.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
        verify(mail, times(1)).send(any(SimpleMailMessage.class));
        assertThat(emails.findByUsername(username)).isEmpty();
    }

    @Test
    void smtpFailuresKeepTheSameCodeAndRetryOnlyWhenDue() {
        String username = start();
        var original = emails.findByUsername(username).getFirst();
        doThrow(new MailSendException("offline")).when(mail).send(any(SimpleMailMessage.class));
        assertThat(worker.deliverPending()).isEqualTo(1);
        var retry = emails.findByUsername(username).getFirst();
        assertThat(retry.token()).isEqualTo(original.token());
        assertThat(retry.tokenHash()).isEqualTo(original.tokenHash());
        assertThat(retry.attempts()).isEqualTo(1);
        assertThat(retry.availableAt()).isAfter(Instant.now());
        assertThat(worker.deliverPending()).isZero();
        assertThat(accounts.existsById(username)).isTrue();
        assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now()).getFirst().tokenHash()).isEqualTo(original.tokenHash());

        emails.save(retry.retryAt(Instant.now().minusSeconds(1)));
        doNothing().when(mail).send(any(SimpleMailMessage.class));
        assertThat(worker.deliverPending()).isEqualTo(1);
        assertThat(emails.findByUsername(username)).isEmpty();
        registrations.confirmEmail(username, original.token());
        assertThat(accounts.findById(username).orElseThrow().emailVerified()).isTrue();
    }

    @Test
    void expiredLeaseCanBeRecoveredAndItsPreviousOwnerCannotDeleteTheNewClaim() {
        String username = start();
        var claimed = queue.claim(emails.findByUsername(username).getFirst());
        assertThat(claimed.leaseOwner()).isNotBlank();
        var expired = new RegistrationEmail(claimed.id(), claimed.username(), claimed.email(), claimed.token(), claimed.tokenHash(),
            claimed.expiresAt(), claimed.availableAt(), Instant.now().minusSeconds(1), claimed.leaseOwner(), claimed.attempts(), claimed.purpose(), claimed.version());
        emails.save(expired);
        var recovered = queue.claim(expired);
        assertThat(recovered.leaseOwner()).isNotEqualTo(claimed.leaseOwner());
        assertThat(recovered.attempts()).isEqualTo(2);
        queue.complete(claimed);
        assertThat(emails.existsById(recovered.id())).isTrue();
        queue.complete(recovered);
        assertThat(emails.existsById(recovered.id())).isFalse();
    }

    @Test
    void resendingKeepsEarlierDeliveryAndConfirmationClearsAllPendingDelivery() {
        String username = start();
        var old = emails.findByUsername(username).getFirst();
        AccountTokenFixtures.allowResend(codes, username, TokenPurpose.EMAIL_VERIFICATION);
        registrations.resendEmailConfirmation(username);
        assertThat(emails.findByUsername(username)).hasSize(2);
        assertThat(queue.claim(old)).isNotNull();
        registrations.confirmEmail(username, old.token());
        assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())).isEmpty();
        assertThat(emails.findByUsername(username)).isEmpty();

        String expiredUser = start();
        var job = emails.findByUsername(expiredUser).getFirst();
        emails.save(new RegistrationEmail(job.id(), job.username(), job.email(), job.token(), job.tokenHash(),
            Instant.now().minusSeconds(1), job.availableAt(), job.leaseUntil(), job.leaseOwner(), job.attempts(), job.purpose(), job.version()));
        assertThat(worker.deliverPending()).isZero();
        assertThat(emails.findByUsername(expiredUser)).isEmpty();
        verifyNoInteractions(mail);
    }

    @Test
    void wrongCodeAttemptsDoNotInvalidateQueuedDeliveryAndWorkerRejectsATransactionalCaller() {
        String username = start();
        assertThatThrownBy(() -> registrations.confirmEmail(username, "!!!!!!!!!!")).isInstanceOf(AccountException.class);
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(transaction -> worker.deliverPending()))
            .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(worker.deliverPending()).isEqualTo(1);
        assertThat(accounts.findById(username).orElseThrow().emailConfirmationAttempts()).isEqualTo(1);
    }
}
