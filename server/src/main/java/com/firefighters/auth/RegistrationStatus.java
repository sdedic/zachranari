package com.firefighters.auth;

import java.time.Instant;

/**
 * Credential-free confirmation/cooldown metadata returned by {@link AccountManagement} and the confirmation endpoints.
 *
 * @param username canonical account identifier
 * @param email pending destination address
 * @param expiresAt expiry of the represented code; the code itself is never included
 * @param resendAvailableAt earliest instant another code may be issued
 * @param resendAfterSeconds remaining cooldown, rounded up to whole seconds and never negative
 */
public record RegistrationStatus(String username, String email, Instant expiresAt,
        Instant resendAvailableAt, long resendAfterSeconds) {}
