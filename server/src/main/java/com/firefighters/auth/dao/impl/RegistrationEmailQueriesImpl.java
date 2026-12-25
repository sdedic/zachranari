package com.firefighters.auth.dao.impl;

import com.firefighters.auth.dao.RegistrationEmail;
import com.firefighters.auth.dao.RegistrationEmailQueries;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;

/**
 * Spring Data fragment implementing {@link RegistrationEmailQueries} with due-time and lease predicates.
 * The caller supplies ordering and paging; the queue performs the subsequent transactional claim.
 */
public class RegistrationEmailQueriesImpl implements RegistrationEmailQueries {
    private final JdbcAggregateOperations aggregates;

    public RegistrationEmailQueriesImpl(JdbcAggregateOperations aggregates) {
        this.aggregates = aggregates;
    }

    @Override
    public List<RegistrationEmail> findReadyForDelivery(Instant now, Pageable pageable) {
        var eligible = Criteria.where("availableAt").lessThanOrEquals(now)
            .and("leaseUntil").lessThanOrEquals(now);
        var query = Query.query(eligible).with(pageable);
        return aggregates.findAll(query, RegistrationEmail.class);
    }
}
