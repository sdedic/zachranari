package com.firefighters.auth.dao;

import java.time.Instant;
import com.firefighters.auth.dao.TokenPurpose;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Internal email outbox row used by {@link com.firefighters.auth.impl.mail.RegistrationEmailQueue};
 * contains raw codes needed for SMTP.
 * The lease owner identifies an individual claim, not a stable worker. Diagnostic output omits code material.
 *
 * @param id job identifier
 * @param username owning account
 * @param email delivery destination
 * @param token raw code; never expose or log
 * @param tokenHash associated account-token key
 * @param expiresAt delivery/code expiry
 * @param availableAt earliest permitted delivery attempt
 * @param leaseUntil claim expiry; epoch when no claim is active
 * @param leaseOwner current claim identifier, or null
 * @param attempts number of claims made, including failed delivery attempts
 * @param purpose confirmation or recovery message purpose
 * @param version optimistic-lock version; null before insertion
 */
@Table("email_confirmations_outbox")
public record RegistrationEmail(@Id String id, String username, String email, String token, String tokenHash,
        Instant expiresAt, Instant availableAt, Instant leaseUntil, String leaseOwner, int attempts, TokenPurpose purpose, @Version Long version) {

    /**
     * Creates a due, unleased initial-verification email job.
     * @param username owning account
     * @param email destination
     * @param token raw code
     * @param tokenHash associated account-token key
     * @param expiresAt code/job expiry
     * @return unsaved job with no attempts
     */
    public static RegistrationEmail pending(String username, String email, String token, String tokenHash, Instant expiresAt) {
        return pending(username, email, token, tokenHash, expiresAt, TokenPurpose.EMAIL_VERIFICATION);
    }

    /**
     * Creates a due, unleased email job for the selected purpose.
     * @param username owning account
     * @param email destination
     * @param token raw code
     * @param tokenHash associated account-token key
     * @param expiresAt code/job expiry
     * @param purpose verification or recovery
     * @return unsaved job with no attempts
     */
    public static RegistrationEmail pending(String username, String email, String token, String tokenHash, Instant expiresAt, TokenPurpose purpose) {
        return new RegistrationEmail(UUID.randomUUID().toString(), username, email, token, tokenHash,
            expiresAt, Instant.now(), Instant.EPOCH, null, 0, purpose, null);
    }

    /**
     * Assigns a lease and increments attempts; queue-level validation/locking is required before persistence.
     * @param owner identifier unique to this claim
     * @param until lease expiry
     * @return claimed copy retaining its optimistic-lock version
     */
    public RegistrationEmail claim(String owner, Instant until) {
        return new RegistrationEmail(id, username, email, token, tokenHash, expiresAt,
            availableAt, until, owner, attempts + 1, purpose, version);
    }

    /**
     * Releases the lease and schedules another attempt, preserving the existing code and attempt count.
     * @param when next eligible delivery time
     * @return unsaved retry copy
     */
    public RegistrationEmail retryAt(Instant when) {
        return new RegistrationEmail(id, username, email, token, tokenHash, expiresAt,
            when, Instant.EPOCH, null, attempts, purpose, version);
    }

    @Override
    public String toString() {
        // Do not expose a queued confirmation code in diagnostic output.
        return "RegistrationEmail[id=" + id + ", username=" + username + ", attempts=" + attempts + "]";
    }
}
