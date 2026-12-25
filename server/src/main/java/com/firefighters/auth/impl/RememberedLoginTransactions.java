package com.firefighters.auth.impl;

import com.firefighters.auth.spring.AccountPrincipal;

import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.dao.PersistentLoginRepository;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serializes remembered-cookie issuance/restoration with account credential changes.
 * Used by {@link com.firefighters.auth.spring.AccountRememberMeServices}; callbacks run while the account is locked.
 */
@Service
public class RememberedLoginTransactions {
    private final AccountRepository accounts;
    private final PersistentLoginRepository logins;

    public RememberedLoginTransactions(AccountRepository accounts, PersistentLoginRepository logins) {
        this.accounts = accounts;
        this.logins = logins;
    }

    // Serialize cookie issuance with password reset, including the credential-generation check.
    /**
     * Checks the locked account before issuing a cookie, serialized with password reset.
     * @param authentication principal from a successful authentication
     * @param issueCookie callback invoked only for an existing, verified, unlocked account with matching credential generation
     * @return whether the callback was invoked; false for an unsupported/stale/ineligible principal
     */
    @Transactional
    public boolean issue(Authentication authentication, Runnable issueCookie) {
        if (!(authentication.getPrincipal() instanceof AccountPrincipal principal)) return false;
        var account = accounts.findForUpdateByUsername(principal.getUsername()).orElse(null);
        if (account == null || !account.emailVerified() || account.isLockedOut(Instant.now())
                || account.credentialsVersion() != principal.credentialsVersion()) return false;
        issueCookie.run();
        return true;
    }

    // The full token check/rotation/principal load must precede or follow a reset atomically.
    // Preserve Spring's token revocation if it detects cookie theft and throws.
    /**
     * Locks the account while the adapter validates/rotates a remembered token and loads its principal.
     * Authentication failures do not roll back token revocation performed by the callback.
     * @param series remembered-login series
     * @param restoreCookie adapter callback running under the account lock
     * @return restored user details
     * @throws org.springframework.security.core.AuthenticationException for a missing series/account, lockout,
     *     or a cookie rejected by the callback
     */
    @Transactional(noRollbackFor = AuthenticationException.class)
    public UserDetails restore(String series, Supplier<UserDetails> restoreCookie) {
        var login = logins.findById(series).orElseThrow(() -> new RememberMeAuthenticationException("Invalid remembered login"));
        var account = accounts.findForUpdateByUsername(login.username()).orElse(null);
        if (account == null || account.isLockedOut(Instant.now())) throw new RememberMeAuthenticationException("Invalid remembered login");
        return restoreCookie.get();
    }
}
