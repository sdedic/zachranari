package com.firefighters.game.dao;

import com.firefighters.game.GamePhase;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jdbc.repository.query.Query;

/** Game persistence with optimistic saves and database-enforced active-owner uniqueness. */
public interface GameRepository extends CrudRepository<Game, String>, GameQueries {
    /** Returns the owner's active game, or empty; terminal history is excluded. */
    @Query("SELECT * FROM games WHERE owner_id = :ownerId AND phase IN ('SETUP', 'ADVERTISED', 'RUNNING')")
    Optional<Game> findActiveByOwnerId(String ownerId);

    /** Finds games in a phase with more than the given number of available human places. */
    List<Game> findByPhaseAndAvailableGreaterThan(GamePhase phase, int available);
}
