package com.firefighters.auth;

import java.time.Instant;

public record RegistrationStatus(String username, String email, Instant expiresAt,
        Instant resendAvailableAt, long resendAfterSeconds) {}
