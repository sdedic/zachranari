package com.firefighters.game;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Persisted game lifecycle; transition authorization belongs to the game workflow. */
public enum GamePhase {
    SETUP, ADVERTISED, RUNNING, TERMINATED, ABANDONED;

    /** Returns the public lowercase phase name; JDBC continues to store the enum constant. */
    @JsonValue
    public String value() { return name().toLowerCase(Locale.ROOT); }

    /** Whether this phase reserves the owner's single active-game slot. */
    public boolean active() {
        return this == SETUP || this == ADVERTISED || this == RUNNING;
    }
}
