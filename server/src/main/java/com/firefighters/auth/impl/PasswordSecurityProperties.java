package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validated password-lockout policy used by {@link com.firefighters.auth.spring.PasswordAuthenticationProvider}.
 *
 * @param passwordMaxAttempts positive consecutive-failure threshold
 * @param passwordLockoutDuration strictly positive lockout duration
 */
@ConfigurationProperties("firefighters.auth")
public record PasswordSecurityProperties(int passwordMaxAttempts, Duration passwordLockoutDuration) {
    /**
     * Validates the bound configuration.
     * @throws IllegalArgumentException if the attempt threshold is less than one or lockout duration is null/nonpositive
     */
    public PasswordSecurityProperties {
        if (passwordMaxAttempts < 1 || passwordLockoutDuration == null || passwordLockoutDuration.isNegative()
                || passwordLockoutDuration.isZero()) throw new IllegalArgumentException("Invalid password lockout configuration");
    }
}
