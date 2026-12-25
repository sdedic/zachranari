package com.firefighters.auth;

import java.time.Instant;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * A rejected password check with attempt/lockout details for {@link PasswordFailure} responses.
 * The password authentication provider uses it for known accounts, including accounts already locked out.
 */
public class PasswordLoginException extends BadCredentialsException {
    private final int remainingAttempts;
    private final Instant lockoutUntil;

    /**
     * Creates a known-account password rejection with a generic public message.
     * @param remainingAttempts remaining incorrect attempts, zero while locked
     * @param lockoutUntil lockout expiry, or null when not locked
     */
    public PasswordLoginException(int remainingAttempts, Instant lockoutUntil) {
        super("Invalid username or password");
        this.remainingAttempts = remainingAttempts;
        this.lockoutUntil = lockoutUntil;
    }

    public int remainingAttempts() { return remainingAttempts; }
    public Instant lockoutUntil() { return lockoutUntil; }
}
