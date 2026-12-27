package com.firefighters.game.dao;

import com.firefighters.game.GamePhase;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;

/** Game persistence with optimistic saves and database-enforced active-owner uniqueness. */
public interface GameRepository extends CrudRepository<Game, String> {
    /** Returns the owner's active game, or empty; terminal history is excluded. */
    Optional<Game> findByActiveOwnerId(String ownerId);

    /** Finds games in a phase with more than the given number of available human places. */
    List<Game> findByPhaseAndAvailableGreaterThan(GamePhase phase, int available);
}
