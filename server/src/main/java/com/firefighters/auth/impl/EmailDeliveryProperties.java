package com.firefighters.auth.impl;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Validated scheduling/retry settings used by {@link com.firefighters.auth.impl.mail.RegistrationEmailWorker}
 * and {@link com.firefighters.auth.impl.mail.RegistrationEmailQueue}.
 *
 * @param pollInterval strictly positive polling delay
 * @param retryDelay strictly positive retry delay
 * @param leaseDuration strictly positive reservation lifetime
 */
@ConfigurationProperties("firefighters.registration.delivery")
public record EmailDeliveryProperties(Duration pollInterval, Duration retryDelay, Duration leaseDuration) {
    /**
     * Validates the bound configuration.
     * @throws IllegalArgumentException if any duration is null, zero, or negative
     */
    public EmailDeliveryProperties {
        if (pollInterval == null || pollInterval.isNegative() || pollInterval.isZero()
                || retryDelay == null || retryDelay.isNegative() || retryDelay.isZero()
                || leaseDuration == null || leaseDuration.isNegative() || leaseDuration.isZero()) {
            throw new IllegalArgumentException("Email delivery durations must be positive");
        }
    }
}
