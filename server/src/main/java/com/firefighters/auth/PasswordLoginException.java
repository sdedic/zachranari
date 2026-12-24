package com.firefighters.auth;

import java.time.Instant;
import org.springframework.security.authentication.BadCredentialsException;

public class PasswordLoginException extends BadCredentialsException {
    private final int remainingAttempts;
    private final Instant lockoutUntil;

    public PasswordLoginException(int remainingAttempts, Instant lockoutUntil) {
        super("Invalid username or password");
        this.remainingAttempts = remainingAttempts;
        this.lockoutUntil = lockoutUntil;
    }

    public int remainingAttempts() { return remainingAttempts; }
    public Instant lockoutUntil() { return lockoutUntil; }
}
