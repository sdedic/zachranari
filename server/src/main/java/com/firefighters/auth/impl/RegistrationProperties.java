package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("firefighters.registration")
public record RegistrationProperties(String from, Duration resendDelay, Duration tokenLifetime, int maxAttempts) {
    public RegistrationProperties {
        if (from == null || from.isBlank() || from.contains("\r") || from.contains("\n")
                || resendDelay == null || resendDelay.isNegative()
                || tokenLifetime == null || tokenLifetime.isNegative() || tokenLifetime.isZero()
                || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid email confirmation configuration");
        }
    }
}
