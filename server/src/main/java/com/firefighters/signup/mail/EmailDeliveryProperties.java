package com.firefighters.signup.mail;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("firefighters.registration.delivery")
public record EmailDeliveryProperties(Duration pollInterval, Duration retryDelay, Duration leaseDuration) {
    public EmailDeliveryProperties {
        if (pollInterval == null || pollInterval.isNegative() || pollInterval.isZero()
                || retryDelay == null || retryDelay.isNegative() || retryDelay.isZero()
                || leaseDuration == null || leaseDuration.isNegative() || leaseDuration.isZero()) {
            throw new IllegalArgumentException("Email delivery durations must be positive");
        }
    }
}
