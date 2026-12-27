package com.firefighters.game.dao;

import com.firefighters.game.GamePhase;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameSettings;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Embedded;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Game aggregate persisted by {@link GameRepository}; projections are rebuilt before each save.
 * Configuration contains nullable overrides, never resolved defaults. Copy mutable options for drafts.
 *
 * @param id game UUID in canonical text form
 * @param ownerId immutable account username
 * @param phase lifecycle phase
 * @param createdAt creation time maintained by persistence
 * @param updatedAt last save time maintained by persistence
 * @param version optimistic row version; null for insertion
 * @param activeOwnerId derived unique ownership reservation; null in terminal phases
 * @param settings queryable projection of configuration core
 * @param specialists effective specialist switch projected for queries
 * @param available additional permitted humans, including replaceable AI slots
 * @param config authoritative configuration; HTTP version is excluded from storage
 */
@Table("games")
public record Game(@Id String id, String ownerId, GamePhase phase, Instant createdAt, Instant updatedAt,
                   @Version Long version, String activeOwnerId,
                   @Embedded(onEmpty = Embedded.OnEmpty.USE_EMPTY) GameSettings settings,
                   boolean specialists, int available, GameConfig config) {
    /** Creates an unsaved private setup; validation and projections run when saved. */
    public static Game setup(String ownerId, GameConfig config) {
        return new Game(UUID.randomUUID().toString(), ownerId, GamePhase.SETUP, null, null, null,
            null, config.core(), false, 0, config);
    }

    /** Returns an unsaved configuration replacement retaining identity and optimistic version. */
    public Game withConfiguration(GameConfig replacement) {
        return new Game(id, ownerId, phase, createdAt, updatedAt, version, activeOwnerId,
            settings, specialists, available, replacement);
    }

    /** Returns an unsaved phase replacement; callers enforce workflow permissions and transitions. */
    public Game withPhase(GamePhase replacement) {
        return new Game(id, ownerId, replacement, createdAt, updatedAt, version, activeOwnerId,
            settings, specialists, available, config);
    }
}
