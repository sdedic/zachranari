package com.firefighters.dao.signup;

import java.time.Instant;
import com.firefighters.dao.auth.TokenPurpose;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

@Table("email_confirmations_outbox")
public record RegistrationEmail(@Id String id, String username, String email, String token, String tokenHash,
        Instant expiresAt, Instant availableAt, Instant leaseUntil, String leaseOwner, int attempts, TokenPurpose purpose, @Version Long version) {

    public static RegistrationEmail pending(String username, String email, String token, String tokenHash, Instant expiresAt) {
        return pending(username, email, token, tokenHash, expiresAt, TokenPurpose.EMAIL_VERIFICATION);
    }

    public static RegistrationEmail pending(String username, String email, String token, String tokenHash, Instant expiresAt, TokenPurpose purpose) {
        return new RegistrationEmail(UUID.randomUUID().toString(), username, email, token, tokenHash,
            expiresAt, Instant.now(), Instant.EPOCH, null, 0, purpose, null);
    }

    public RegistrationEmail claim(String owner, Instant until) {
        return new RegistrationEmail(id, username, email, token, tokenHash, expiresAt,
            availableAt, until, owner, attempts + 1, purpose, version);
    }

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
