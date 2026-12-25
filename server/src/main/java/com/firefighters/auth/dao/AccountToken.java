package com.firefighters.auth.dao;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Hashed verification/recovery token stored by {@link AccountTokenRepository}; not an HTTP representation.
 *
 * @param tokenHash encoded code and primary key; the raw code is not stored here
 * @param username owning account
 * @param purpose operation the code can authorize
 * @param targetEmail address to which the code is bound
 * @param issuedAt issuance time
 * @param expiresAt exclusive validity limit
 * @param resendAvailableAt earliest new issuance time; may outlive code validity
 */
@Table("account_tokens")
public record AccountToken(@Id String tokenHash, String username, TokenPurpose purpose, String targetEmail,
        Instant issuedAt, Instant expiresAt, Instant resendAvailableAt) {}
