package com.firefighters.auth.spring;

import com.firefighters.auth.dao.Account;
import java.time.Instant;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/**
 * Security principal built from {@link Account}, carrying its credential generation for session invalidation.
 * Confirmed accounts receive the player role; pending accounts receive only the registration role.
 */
public class AccountPrincipal extends User {
    private final long credentialsVersion;

    public AccountPrincipal(Account account) {
        super(account.username(), account.passwordHash(), true, true, true, !account.isLockedOut(Instant.now()),
            AuthorityUtils.createAuthorityList(account.emailVerified() ? "ROLE_PLAYER" : "ROLE_REGISTRATION"));
        credentialsVersion = account.credentialsVersion();
    }

    public long credentialsVersion() { return credentialsVersion; }
}
