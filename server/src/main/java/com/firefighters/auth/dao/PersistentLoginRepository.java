package com.firefighters.auth.dao;

import java.util.List;
import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

/**
 * Stores remembered-login series for the Spring token adapter and account credential-revocation flows.
 *
 * @see PersistentLogin
 */
public interface PersistentLoginRepository extends CrudRepository<PersistentLogin, String> {
    /**
     * Locks the series for rotation; call inside the transaction performing the update.
     * @param series remembered-login series
     * @return matching row, or empty; lock lasts until transaction completion
     */
    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<PersistentLogin> findBySeries(String series);

    /**
     * Lists remembered-login rows owned by an account.
     * @param username account name
     * @return matching series
     */
    List<PersistentLogin> findByUsername(String username);

    /**
     * Counts an account's remembered-login series.
     * @param username account name
     * @return row count
     */
    long countByUsername(String username);

    /**
     * Revokes every remembered-login series for an account.
     * @param username account name
     */
    void deleteByUsername(String username);
}
