package com.firefighters.auth.dao;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;

/**
 * Stores hashed confirmation/recovery tokens for {@link com.firefighters.auth.AccountManagement}.
 * Tokens for the same account and purpose may coexist; destination and expiry checks belong to the service.
 */
public interface AccountTokenRepository extends CrudRepository<AccountToken, String> {
    /**
     * Finds the latest token, including expired tokens that can still enforce a cooldown.
     * @param username owning account
     * @param purpose token purpose
     * @return latest issuance with deterministic expiry/hash tie-breakers, or empty
     */
    Optional<AccountToken> findFirstByUsernameAndPurposeOrderByIssuedAtDescExpiresAtDescTokenHashAsc(String username, TokenPurpose purpose);
    /**
     * Finds unexpired candidates; the service must still check target email and supplied code.
     * @param username owning account
     * @param purpose token purpose
     * @param now exclusive expiry cutoff
     * @return matching candidates without a defined order
     */
    List<AccountToken> findByUsernameAndPurposeAndExpiresAtAfter(String username, TokenPurpose purpose, Instant now);
    /**
     * Lists all tokens for a purpose, including expired tokens, for pruning/revocation workflows.
     * @param username owning account
     * @param purpose token purpose
     * @return matching tokens
     */
    List<AccountToken> findByUsernameAndPurpose(String username, TokenPurpose purpose);
    /**
     * Revokes every token of the selected purpose for an account.
     * @param username owning account
     * @param purpose purpose to revoke
     */
    void deleteByUsernameAndPurpose(String username, TokenPurpose purpose);

    /**
     * Deletes tokens only when both validity and resend cooldown have ended.
     * @param now inclusive expiry/cooldown cutoff
     * @return deleted row count
     */
    @Modifying
    @Query("DELETE FROM account_tokens WHERE expires_at <= :now AND resend_available_at <= :now")
    int deleteExpired(Instant now);
}
