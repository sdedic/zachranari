package com.firefighters.game;

/** Persisted game lifecycle; transition authorization belongs to the game workflow. */
public enum GamePhase {
    SETUP, ADVERTISED, RUNNING, TERMINATED, ABANDONED;

    /** Whether this phase reserves the owner's single active-game slot. */
    public boolean active() {
        return this == SETUP || this == ADVERTISED || this == RUNNING;
    }
}
