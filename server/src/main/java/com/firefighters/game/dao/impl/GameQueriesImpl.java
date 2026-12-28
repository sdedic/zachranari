package com.firefighters.game.dao.impl;

import com.firefighters.game.GameFilter;
import com.firefighters.game.GameListing;
import com.firefighters.game.GamePhase;
import com.firefighters.game.dao.Game;
import com.firefighters.game.dao.GameQueries;
import java.util.Arrays;
import org.springframework.data.domain.Sort;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;

/** Executes visibility-constrained discovery, counting and paging in the database. */
public class GameQueriesImpl implements GameQueries {
    private final JdbcAggregateOperations aggregates;

    /** Uses mapped JDBC aggregates and dialect-aware query generation. */
    public GameQueriesImpl(JdbcAggregateOperations aggregates) { this.aggregates = aggregates; }

    @Override public GameListing findVisible(String requesterId, GameFilter filter, long offset, int size, Sort sort) {
        var publicPhases = Arrays.stream(GamePhase.values()).filter(GamePhase::readableByOthers).toList();
        var visible = Criteria.where("ownerId").is(requesterId).or("phase").in(publicPhases);
        var criteria = Criteria.empty().and(visible);
        if (filter.phase() != null) criteria = criteria.and("phase").is(filter.phase());
        if (filter.ownerId() != null) criteria = criteria.and("ownerId").is(filter.ownerId());
        if (filter.mode() != null) criteria = criteria.and("core.mode").is(filter.mode());
        if (filter.difficulty() != null) criteria = criteria.and("core.difficulty").is(filter.difficulty());
        if (filter.minAvailable() != null) criteria = criteria.and("available").greaterThanOrEquals(filter.minAvailable());
        if (filter.name() != null && !filter.name().isEmpty()) {
            // Escape SQL wildcards so searches treat user text as a literal substring.
            String name = filter.name().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            criteria = criteria.and("core.name").like("%" + name + "%").ignoreCase(true);
        }
        var query = Query.query(criteria);
        long total = aggregates.count(query, Game.class);
        var content = aggregates.findAll(query.sort(sort).offset(offset).limit(size), Game.class);
        return new GameListing(content.stream().map(Game::summary).toList(), total);
    }
}
