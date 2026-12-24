package com.firefighters.auth;

/** An application failure; the HTTP adapter chooses its status and response representation. */
public class AccountException extends RuntimeException {
    public enum Reason { INVALID_INPUT, INVALID_CODE, NOT_FOUND, CONFLICT, TOO_MANY_REQUESTS }

    private final Reason reason;
    private final RegistrationStatus registration;

    public AccountException(Reason reason, String message) { this(reason, message, null); }

    public AccountException(Reason reason, String message, RegistrationStatus registration) {
        super(message);
        this.reason = reason;
        this.registration = registration;
    }

    public Reason reason() { return reason; }
    public RegistrationStatus registration() { return registration; }
}
