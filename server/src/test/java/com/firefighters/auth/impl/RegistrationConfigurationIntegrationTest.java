package com.firefighters.auth.impl;

import com.firefighters.auth.AccountException;
import com.firefighters.auth.AccountManagement;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "firefighters.registration.resend-delay=120s", "firefighters.registration.token-lifetime=5m",
    "firefighters.registration.max-attempts=2"
})
@ActiveProfiles("test")
class RegistrationConfigurationIntegrationTest {
    @MockitoBean JavaMailSender mail;
    @Autowired AccountManagement registrations;
    @Autowired RegistrationEmailRepository emails;

    @AfterEach
    void clearQueuedEmails() { emails.deleteAll(); }

    @Test
    void appliesConfiguredResendDelayExpiryAndAttemptLimit() {
        registrations.register("configured_player", "correct horse battery", "configured@example.test");
        var state = registrations.registrationStatus("configured_player");
        assertThat(state.resendAfterSeconds()).isBetween(119L, 120L);
        assertThat(state.expiresAt()).isBetween(Instant.now().plusSeconds(299), Instant.now().plusSeconds(301));
        assertThatThrownBy(() -> registrations.resendEmailConfirmation("configured_player"))
            .isInstanceOf(AccountException.class)
            .satisfies(error -> assertThat(((AccountException) error).reason()).isEqualTo(AccountException.Reason.TOO_MANY_REQUESTS));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> registrations.confirmEmail("configured_player", "!!!!!!!!!!"))
                .isInstanceOf(AccountException.class);
        }
        assertThatThrownBy(() -> registrations.confirmEmail("configured_player", "!!!!!!!!!!"))
            .hasMessageContaining("Too many incorrect codes");
    }
}
