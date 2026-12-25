package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validated confirmation-message policy used by {@link com.firefighters.auth.AccountManagement}
 * and {@link com.firefighters.auth.impl.mail.ConfirmationMailer}.
 *
 * @param from nonblank sender without CR/LF characters
 * @param resendDelay nonnegative issuance cooldown
 * @param tokenLifetime strictly positive code lifetime
 * @param maxAttempts positive incorrect-code limit
 */
@ConfigurationProperties("firefighters.registration")
public record RegistrationProperties(String from, Duration resendDelay, Duration tokenLifetime, int maxAttempts) {
    /**
     * Validates the bound configuration.
     * @throws IllegalArgumentException if the sender is blank/contains CR or LF, a duration is invalid, or maxAttempts is less than one
     */
    public RegistrationProperties {
        if (from == null || from.isBlank() || from.contains("\r") || from.contains("\n")
                || resendDelay == null || resendDelay.isNegative()
                || tokenLifetime == null || tokenLifetime.isNegative() || tokenLifetime.isZero()
                || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid email confirmation configuration");
        }
    }
}
