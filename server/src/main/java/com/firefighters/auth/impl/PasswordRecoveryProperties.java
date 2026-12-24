package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("firefighters.password-recovery")
public record PasswordRecoveryProperties(Duration resendDelay, Duration tokenLifetime, int maxAttempts) {
    public PasswordRecoveryProperties {
        if (resendDelay == null || resendDelay.isNegative() || tokenLifetime == null || tokenLifetime.isNegative()
                || tokenLifetime.isZero() || maxAttempts < 1) throw new IllegalArgumentException("Invalid recovery configuration");
    }
}
