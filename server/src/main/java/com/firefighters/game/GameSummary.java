package com.firefighters.game;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.firefighters.setup.GameSettings;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Objects;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Embedded;

/**
 * Shared immutable game identity, lifecycle, timestamps, and base settings returned by {@link GameService}.
 * Base settings serialize as top-level fields; the persistent game extends this value structure.
 */
@Schema(requiredProperties = {"id", "ownerId", "phase", "createdAt", "updatedAt", "name", "players", "humans",
    "aiCount", "aiPolicy", "firefighters", "mode", "difficulty", "randomRoles", "available"})
public class GameSummary {
    @Id @JsonProperty private final String id;
    @JsonProperty private final String ownerId;
    @JsonProperty private final GamePhase phase;
    @JsonProperty private final Instant createdAt;
    @JsonProperty private final Instant updatedAt;
    @JsonProperty @JsonUnwrapped
    @Embedded(onEmpty = Embedded.OnEmpty.USE_EMPTY)
    private final GameSettings core;
    @JsonProperty private final int available;

    /**
     * Creates shared game data; timestamps are null only before the game is first saved.
     * @param id game UUID in canonical text form
     * @param ownerId immutable account username
     * @param phase lifecycle phase
     * @param createdAt persisted creation instant
     * @param updatedAt last save instant
     * @param core base settings, flattened in summary JSON
     * @param available additional permitted humans
     */
    public GameSummary(String id, String ownerId, GamePhase phase, Instant createdAt, Instant updatedAt,
                       GameSettings core, int available) {
        this.id = id;
        this.ownerId = ownerId;
        this.phase = phase;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.core = core;
        this.available = available;
    }

    /** Returns the game UUID. */
    public String id() { return id; }
    /** Returns the immutable account owner. */
    public String ownerId() { return ownerId; }
    /** Returns the lifecycle phase. */
    public GamePhase phase() { return phase; }
    /** Returns the persisted creation instant, or null before insertion. */
    public Instant createdAt() { return createdAt; }
    /** Returns the last save instant, or null before insertion. */
    public Instant updatedAt() { return updatedAt; }
    /** Returns the shared immutable base settings. */
    public GameSettings core() { return core; }
    /** Returns additional permitted humans, including replaceable AI places. */
    public int available() { return available; }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (other == null || getClass() != other.getClass()) return false;
        var that = (GameSummary) other;
        return available == that.available && Objects.equals(id, that.id) && Objects.equals(ownerId, that.ownerId)
            && phase == that.phase && Objects.equals(createdAt, that.createdAt)
            && Objects.equals(updatedAt, that.updatedAt) && Objects.equals(core, that.core);
    }

    @Override public int hashCode() {
        return Objects.hash(id, ownerId, phase, createdAt, updatedAt, core, available);
    }
}
