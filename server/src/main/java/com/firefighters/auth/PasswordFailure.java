package com.firefighters.auth;

import java.time.Instant;

/**
 * Rejected password-check response used by login and profile-update HTTP adapters.
 *
 * @param message context-specific failure description
 * @param remainingAttempts attempts left for a known account, zero while locked, or null when unavailable
 * @param lockoutUntil lockout expiry, or null when no lockout information applies
 */
public record PasswordFailure(String message, Integer remainingAttempts, Instant lockoutUntil) {}
