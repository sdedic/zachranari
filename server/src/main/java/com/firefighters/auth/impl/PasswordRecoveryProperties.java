package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validated password-recovery policy used by {@link com.firefighters.auth.AccountManagement}.
 *
 * @param resendDelay nonnegative issuance cooldown
 * @param tokenLifetime strictly positive code lifetime
 * @param maxAttempts positive incorrect-code limit
 */
@ConfigurationProperties("firefighters.password-recovery")
public record PasswordRecoveryProperties(Duration resendDelay, Duration tokenLifetime, int maxAttempts) {
    /**
     * Validates the bound configuration.
     * @throws IllegalArgumentException if a duration is null/negative, lifetime is zero, or maxAttempts is less than one
     */
    public PasswordRecoveryProperties {
        if (resendDelay == null || resendDelay.isNegative() || tokenLifetime == null || tokenLifetime.isNegative()
                || tokenLifetime.isZero() || maxAttempts < 1) throw new IllegalArgumentException("Invalid recovery configuration");
    }
}
