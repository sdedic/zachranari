package com.firefighters.auth.dao;

import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

/**
 * Account persistence used by {@link com.firefighters.auth.AccountManagement} and security adapters.
 * Ordinary lookups do not request an explicit write lock; mutating account workflows use
 * {@link #findForUpdateByUsername(String)} inside a transaction.
 */
public interface AccountRepository extends CrudRepository<Account, String> {
    /**
     * Looks up the exact canonical name without an explicit row lock; empty if absent.
     * @param username canonical name
     * @return matching account, if present
     */
    Optional<Account> findByUsername(String username);
    /**
     * Looks up the exact current normalized email, not a proposed address.
     * @param email normalized address
     * @return matching account, if present
     */
    Optional<Account> findByEmail(String email);

    /**
     * Acquires a pessimistic write lock for a read/check/update workflow; call inside its transaction.
     * @param username canonical name
     * @return matching account, or empty; the lock lasts until transaction completion
     */
    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateByUsername(String username);
}
