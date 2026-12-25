package com.firefighters.auth.dao;

import java.time.Instant;
import com.firefighters.auth.dao.TokenPurpose;
import java.util.List;
import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;

/**
 * Transactional outbox persistence used by account operations and the email-delivery queue.
 *
 * @see RegistrationEmail
 * @see RegistrationEmailQueries
 */
public interface RegistrationEmailRepository extends CrudRepository<RegistrationEmail, String>,
        PagingAndSortingRepository<RegistrationEmail, String>, RegistrationEmailQueries {

    /**
     * Locks a matching outbox row for claim/acknowledgement; account-first workflows lock the account beforehand.
     * @param id job identifier
     * @param username owning account
     * @return matching job, or empty; lock lasts until transaction completion
     */
    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<RegistrationEmail> findByIdAndUsername(String id, String username);

    /**
     * Lists an account's queued verification/recovery messages.
     * @param username owning account
     * @return matching jobs
     */
    List<RegistrationEmail> findByUsername(String username);

    /**
     * Removes all queued messages for an account.
     * @param username owning account
     */
    void deleteByUsername(String username);

    /**
     * Removes queued messages for one account operation.
     * @param username owning account
     * @param purpose message purpose
     */
    void deleteByUsernameAndPurpose(String username, TokenPurpose purpose);

    /**
     * Deletes jobs whose expiry is at or before the supplied instant.
     * @param now inclusive expiry cutoff
     * @return deleted row count
     */
    @Modifying
    @Query("DELETE FROM email_confirmations_outbox WHERE expires_at <= :now")
    int deleteExpired(Instant now);
}
