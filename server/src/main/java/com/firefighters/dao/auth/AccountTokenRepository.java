package com.firefighters.dao.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;

public interface AccountTokenRepository extends CrudRepository<AccountToken, String> {
    Optional<AccountToken> findFirstByUsernameAndPurposeOrderByIssuedAtDescExpiresAtDescTokenHashAsc(String username, TokenPurpose purpose);
    List<AccountToken> findByUsernameAndPurposeAndExpiresAtAfter(String username, TokenPurpose purpose, Instant now);
    List<AccountToken> findByUsernameAndPurpose(String username, TokenPurpose purpose);
    void deleteByUsernameAndPurpose(String username, TokenPurpose purpose);

    @Modifying
    @Query("DELETE FROM account_tokens WHERE expires_at <= :now AND resend_available_at <= :now")
    int deleteExpired(Instant now);
}
