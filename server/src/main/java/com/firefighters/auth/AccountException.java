package com.firefighters.auth;

/**
 * An account-operation failure whose {@link Reason} is mapped to HTTP by the auth exception advice.
 * Optional {@link RegistrationStatus} supplies confirmation/cooldown metadata; no credentials belong in the message.
 *
 * @see AccountManagement
 */
public class AccountException extends RuntimeException {
    /**
     * Stable account-failure categories translated to HTTP by the auth exception advice.
     */
    public enum Reason { INVALID_INPUT, INVALID_CODE, NOT_FOUND, CONFLICT, TOO_MANY_REQUESTS }

    private final Reason reason;
    private final RegistrationStatus registration;

    /**
     * Creates a failure without confirmation metadata.
     * @param reason application failure category
     * @param message credential-free explanation
     */
    public AccountException(Reason reason, String message) { this(reason, message, null); }

    /**
     * Creates a failure with optional confirmation/cooldown metadata.
     * @param reason application failure category
     * @param message credential-free explanation
     * @param registration related confirmation metadata, or null
     */
    public AccountException(Reason reason, String message, RegistrationStatus registration) {
        super(message);
        this.reason = reason;
        this.registration = registration;
    }

    public Reason reason() { return reason; }
    public RegistrationStatus registration() { return registration; }
}
