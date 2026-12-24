package com.firefighters.dao.auth;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

@Table("persistent_logins")
public record PersistentLogin(@Id String series, String username, String token, Instant lastUsed, @Version Long version) {
    public PersistentLogin rotate(String token, Instant lastUsed) {
        return new PersistentLogin(series, username, token, lastUsed, version);
    }
}
