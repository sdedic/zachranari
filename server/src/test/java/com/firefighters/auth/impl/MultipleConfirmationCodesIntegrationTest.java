package com.firefighters.auth.impl;

import com.firefighters.auth.AccountTokenFixtures;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.signup.RegistrationEmail;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import com.firefighters.auth.AccountException;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.impl.mail.RegistrationEmailWorker;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class MultipleConfirmationCodesIntegrationTest {
    @Autowired AccountManagement registrations;
    @Autowired AccountTokenRepository codes;
    @Autowired RegistrationEmailRepository emails;
    @Autowired AccountRepository accounts;
    @Autowired RegistrationEmailWorker delivery;
    @MockitoBean JavaMailSender mail;

    @AfterEach
    void clearQueuedEmails() { emails.deleteAll(); }

    private String start() {
        String username = "multi_" + UUID.randomUUID().toString().substring(0, 8);
        registrations.register(username, "correct horse battery", username + "@example.test");
        return username;
    }

    private void resend(String username) {
        AccountTokenFixtures.allowResend(codes, username, TokenPurpose.EMAIL_VERIFICATION);
        registrations.resendEmailConfirmation(username);
    }

    private List<RegistrationEmail> issueThree(String username) {
        var issued = new ArrayList<RegistrationEmail>();
        issued.add(emails.findByUsername(username).getFirst());
        for (int i = 0; i < 2; i++) {
            resend(username);
            issued.add(emails.findByUsername(username).stream()
                .filter(email -> issued.stream().noneMatch(previous -> previous.id().equals(email.id())))
                .findFirst().orElseThrow());
        }
        return issued;
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void anyIssuedCodeConfirmsAndRevokesEveryCodeEvenAfterDelivery(int codeIndex) {
        String username = start();
        var issued = issueThree(username);
        assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())).hasSize(3);
        assertThat(delivery.deliverPending()).isEqualTo(3);
        verify(mail, times(3)).send(any(SimpleMailMessage.class));
        assertThat(emails.findByUsername(username)).isEmpty();

        registrations.confirmEmail(username, issued.get(codeIndex).token());

        assertThat(accounts.findById(username).orElseThrow().emailVerified()).isTrue();
        assertThat(codes.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        for (var email : issued) {
            assertThat(codes.existsById(email.tokenHash())).isFalse();
            assertThatThrownBy(() -> registrations.confirmEmail(username, email.token()))
                .isInstanceOf(AccountException.class);
        }
    }

    @Test
    void expiredEarlierCodeCannotBeUsedWhileNewerCodeStillWorks() {
        String username = start();
        var first = emails.findByUsername(username).getFirst();
        resend(username);
        var second = emails.findByUsername(username).stream().filter(email -> !email.id().equals(first.id())).findFirst().orElseThrow();
        AccountTokenFixtures.expireAt(codes, first.tokenHash(), Instant.now().minusSeconds(1));

        assertThatThrownBy(() -> registrations.confirmEmail(username, first.token())).isInstanceOf(AccountException.class);
        assertThat(accounts.findById(username).orElseThrow().emailVerified()).isFalse();
        // The expired email is also discarded rather than delivered alongside the new code.
        assertThat(delivery.deliverPending()).isEqualTo(1);
        registrations.confirmEmail(username, second.token());
    }

    @Test
    void wrongGuessCountsOnceAcrossAllCodesAndLockoutAppliesToEarlierCodes() {
        String username = start();
        var issued = issueThree(username);
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(() -> registrations.confirmEmail(username, "0000000000")).isInstanceOf(AccountException.class);
            assertThat(accounts.findById(username).orElseThrow().emailConfirmationAttempts()).isEqualTo(attempt);
        }
        assertThatThrownBy(() -> registrations.confirmEmail(username, issued.getFirst().token()))
            .hasMessageContaining("Too many incorrect codes");
    }

    @Test
    void earlierCodeIsScopedToItsAccountAndExpiredCodesArePrunedOnResend() {
        String username = start();
        var first = emails.findByUsername(username).getFirst();
        resend(username);
        String other = start();
        assertThatThrownBy(() -> registrations.confirmEmail(other, first.token())).isInstanceOf(AccountException.class);
        assertThat(accounts.findById(other).orElseThrow().emailVerified()).isFalse();

        AccountTokenFixtures.expireAt(codes, first.tokenHash(), Instant.now().minusSeconds(1));
        resend(username);
        assertThat(codes.existsById(first.tokenHash())).isFalse();
        assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())).hasSize(2);
    }

    @Test
    void concurrentConfirmationWithDifferentValidCodesCompletesOnlyOnce() throws Exception {
        String username = start();
        var issued = issueThree(username);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = executor.invokeAll(issued.stream().map(email -> (java.util.concurrent.Callable<String>) () -> {
                try {
                    registrations.confirmEmail(username, email.token());
                    return "confirmed";
                } catch (AccountException exception) {
                    return exception.reason().name();
                }
            }).toList());
            var statuses = new ArrayList<String>();
            for (var result : results) statuses.add(result.get());
            assertThat(statuses).containsExactlyInAnyOrder("confirmed", "CONFLICT", "CONFLICT");
        }
        assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())).isEmpty();
        assertThat(emails.findByUsername(username)).isEmpty();
    }
}
