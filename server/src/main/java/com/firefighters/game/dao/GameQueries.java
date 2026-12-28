package com.firefighters.game.dao;

import com.firefighters.game.GameFilter;
import com.firefighters.game.GameListing;
import org.springframework.data.domain.Sort;

/** Bounded game discovery used by the public game service. */
public interface GameQueries {
    /**
     * Applies visibility and all filters to both results and total count before paging.
     * @param requesterId trusted account identity; sees own games and games at/after advertisement
     * @param filter validated non-null filters
     * @param offset zero-based first result index
     * @param size validated maximum result count, 1–100
     * @param sort allowlisted aggregate-property ordering
     * @return matching summary projections and total count
     */
    GameListing findVisible(String requesterId, GameFilter filter, long offset, int size, Sort sort);
}
