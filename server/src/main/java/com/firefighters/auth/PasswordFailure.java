package com.firefighters.auth;

import java.time.Instant;

public record PasswordFailure(String message, Integer remainingAttempts, Instant lockoutUntil) {}
