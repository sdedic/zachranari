package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("firefighters.auth")
public record PasswordSecurityProperties(int passwordMaxAttempts, Duration passwordLockoutDuration) {
    public PasswordSecurityProperties {
        if (passwordMaxAttempts < 1 || passwordLockoutDuration == null || passwordLockoutDuration.isNegative()
                || passwordLockoutDuration.isZero()) throw new IllegalArgumentException("Invalid password lockout configuration");
    }
}
