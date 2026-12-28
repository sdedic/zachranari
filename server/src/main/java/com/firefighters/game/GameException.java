package com.firefighters.game;

import io.swagger.v3.oas.annotations.media.Schema;

/** Application failure from {@link GameService} or {@link com.firefighters.setup.GameSetupService}; HTTP mapping belongs to later REST advice. */
public class GameException extends RuntimeException {
    /** Service failure categories, independent of HTTP. */
    @Schema(name = "GameFailureReason")
    public enum Reason { INVALID_INPUT, NOT_FOUND, FORBIDDEN, CONFLICT }

    private final Reason reason;
    private final GameError error;
    private final Object data;

    /** Creates a failure with a safe response body and no additional context. */
    public GameException(Reason reason, GameError error) {
        this(reason, error, null);
    }

    /**
     * Creates a failure with optional context safe to expose to its requester.
     * @param data additional result data, or null; ownership conflicts supply the existing GameSummary
     */
    public GameException(Reason reason, GameError error, Object data) {
        super(error.message());
        this.reason = reason;
        this.error = error;
        this.data = data;
    }

    /** Returns the category used by the transport adapter. */
    public Reason reason() { return reason; }

    /** Returns safe error data; no persistence exception is exposed. */
    public GameError error() { return error; }

    /** Returns additional failure context, or null when absent. */
    public Object data() { return data; }
}
