package com.firefighters.auth.dao;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Remembered-login secret stored by {@link PersistentLoginRepository}; never expose through HTTP or logs.
 *
 * @param series persistent browser-login series and primary key
 * @param username owning account
 * @param token current secret, rotated after successful automatic login
 * @param lastUsed last issuance/rotation time
 * @param version optimistic-lock version; null before insertion
 */
@Table("persistent_logins")
public record PersistentLogin(@Id String series, String username, String token, Instant lastUsed, @Version Long version) {
    /**
     * Creates a replacement-secret copy retaining the series and optimistic-lock version.
     * @param token new secret
     * @param lastUsed rotation instant
     * @return unsaved login row
     */
    public PersistentLogin rotate(String token, Instant lastUsed) {
        return new PersistentLogin(series, username, token, lastUsed, version);
    }
}
