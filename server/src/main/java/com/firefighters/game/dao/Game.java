package com.firefighters.game.dao;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.firefighters.game.GamePhase;
import com.firefighters.game.GameSummary;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameSettings;
import com.firefighters.setup.RuleOptions;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Game aggregate extending the shared summary with persistence version and mutable rule overrides.
 * Base settings exist once, in SQL columns; config() assembles them with stored overrides on demand.
 * Database constraints enforce active ownership without an application-maintained helper field.
 */
@Table("games")
public final class Game extends GameSummary {
    @Version @JsonProperty private final Long version;
    @JsonProperty private final boolean specialists;
    @Column("config") @JsonProperty private final RuleOptions options;

    /**
     * Maps a complete aggregate; mutable options are copied to isolate caller drafts.
     * @param id game UUID
     * @param ownerId immutable account username
     * @param phase lifecycle phase
     * @param createdAt creation time maintained by persistence
     * @param updatedAt last save time maintained by persistence
     * @param core authoritative base settings, mapped to SQL columns
     * @param available searchable human availability
     * @param version optimistic row version; null for insertion
     * @param specialists effective specialist switch projected for queries
     * @param options nullable overrides, stored as versioned JSON in the config column
     */
    @PersistenceCreator
    public Game(String id, String ownerId, GamePhase phase, Instant createdAt, Instant updatedAt,
                GameSettings core, int available, Long version, boolean specialists, RuleOptions options) {
        super(id, ownerId, phase, createdAt, updatedAt, core, available);
        this.version = version;
        this.specialists = specialists;
        this.options = options == null ? new RuleOptions() : new RuleOptions(options);
    }

    /** Creates unsaved private setup; validation, timestamps, and projections run when saved. */
    public static Game setup(String ownerId, GameConfig config) {
        return new Game(UUID.randomUUID().toString(), ownerId, GamePhase.SETUP, null, null,
            config.core(), 0, null, false, config.options());
    }

    /** Returns the optimistic row version, or null before insertion. */
    public Long version() { return version; }
    /** Returns the effective specialist switch projected for queries. */
    public boolean specialists() { return specialists; }
    /** Returns mutable rule overrides; copy them when isolating drafts. */
    public RuleOptions options() { return options; }
    /** Constructs configuration from the single base-settings value and current overrides. */
    public GameConfig config() { return new GameConfig(core(), options); }
    /** Returns a pure summary snapshot without persistence-only fields or overrides. */
    public GameSummary summary() {
        return new GameSummary(id(), ownerId(), phase(), createdAt(), updatedAt(), core(), available());
    }

    /** Returns an unsaved configuration replacement retaining identity and optimistic version. */
    public Game withConfiguration(GameConfig replacement) {
        return new Game(id(), ownerId(), phase(), createdAt(), updatedAt(), replacement.core(), available(),
            version, specialists, replacement.options());
    }

    /** Returns an unsaved phase replacement; callers enforce workflow permissions and transitions. */
    public Game withPhase(GamePhase replacement) {
        return new Game(id(), ownerId(), replacement, createdAt(), updatedAt(), core(), available(),
            version, specialists, options);
    }

    /** Returns the versioned copy used by Spring Data JDBC optimistic locking. */
    public Game withVersion(Long replacement) {
        return new Game(id(), ownerId(), phase(), createdAt(), updatedAt(), core(), available(),
            replacement, specialists, options);
    }

    @Override public boolean equals(Object other) {
        if (!super.equals(other)) return false;
        var that = (Game) other;
        return specialists == that.specialists && Objects.equals(version, that.version) && Objects.equals(options, that.options);
    }

    @Override public int hashCode() { return Objects.hash(super.hashCode(), version, specialists, options); }
}
