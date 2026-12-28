package com.firefighters.game;

import io.swagger.v3.oas.annotations.media.Schema;

/** Application failure from {@link GameService} or {@link com.firefighters.setup.GameSetupService}; HTTP mapping belongs to later REST advice. */
public class GameException extends RuntimeException {
    /** Service failure categories, independent of HTTP. */
    @Schema(name = "GameFailureReason")
    public enum Reason { INVALID_INPUT, NOT_FOUND, FORBIDDEN, CONFLICT }

    private final Reason reason;
    private final GameError error;

    /** Creates a failure with a safe response body and field messages. */
    public GameException(Reason reason, GameError error) {
        super(error.message());
        this.reason = reason;
        this.error = error;
    }

    /** Returns the category used by the transport adapter. */
    public Reason reason() { return reason; }

    /** Returns safe error data; no persistence exception is exposed. */
    public GameError error() { return error; }
}
