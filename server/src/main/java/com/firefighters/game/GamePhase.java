package com.firefighters.game;

import com.fasterxml.jackson.annotation.JsonValue;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Locale;

/** Persisted game lifecycle; transition authorization belongs to the game workflow. */
@Schema(name = "GamePhase", enumAsRef = true)
public enum GamePhase {
    SETUP, ADVERTISED, RUNNING, TERMINATED, ABANDONED;

    /** Returns the public lowercase phase name; JDBC continues to store the enum constant. */
    @JsonValue
    public String value() { return name().toLowerCase(Locale.ROOT); }

    /** Whether confirmed nonowners may read game summaries and full configuration in this phase. */
    public boolean readableByOthers() {
        return switch (this) {
            case SETUP -> false;
            case ADVERTISED, RUNNING, TERMINATED, ABANDONED -> true;
        };
    }

    /** Whether this phase reserves the owner's single active-game slot. */
    public boolean active() {
        return this == SETUP || this == ADVERTISED || this == RUNNING;
    }
}
