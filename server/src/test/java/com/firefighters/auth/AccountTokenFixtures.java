package com.firefighters.auth;

import com.firefighters.dao.auth.AccountToken;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import java.time.Instant;

public final class AccountTokenFixtures {
    public static void allowResend(AccountTokenRepository tokens, String username, TokenPurpose purpose) {
        var token = tokens.findFirstByUsernameAndPurposeOrderByIssuedAtDescExpiresAtDescTokenHashAsc(username, purpose).orElseThrow();
        tokens.save(new AccountToken(token.tokenHash(), username, purpose, token.targetEmail(), token.issuedAt(),
            token.expiresAt(), Instant.now().minusSeconds(1)));
    }

    public static void expireAt(AccountTokenRepository tokens, String hash, Instant expiry) {
        var token = tokens.findById(hash).orElseThrow();
        tokens.save(new AccountToken(token.tokenHash(), token.username(), token.purpose(), token.targetEmail(),
            token.issuedAt(), expiry, token.resendAvailableAt()));
    }
}
