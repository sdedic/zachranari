package com.firefighters.auth.spring;

import com.firefighters.auth.PasswordLoginException;
import com.firefighters.auth.impl.PasswordSecurityProperties;

import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.Usernames;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies passwords and persists consecutive-failure/lockout state for account login and profile password checks.
 * Uses a dummy password hash for unknown/locked accounts; failed attempts commit despite authentication exceptions.
 *
 * @see PasswordLoginException
 */
@Service
public class PasswordAuthenticationProvider implements AuthenticationProvider {
    private static final Logger LOG = LoggerFactory.getLogger(PasswordAuthenticationProvider.class);
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final PasswordSecurityProperties settings;
    private final String dummyHash;

    public PasswordAuthenticationProvider(AccountRepository accounts, PasswordEncoder passwords, PasswordSecurityProperties settings) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.settings = settings;
        dummyHash = passwords.encode("unknown-account-dummy-password");
    }

    /**
     * Verifies credentials under an account write lock and returns current confirmed/pending authorities.
     * Successful checks clear password failures. Rejected known-account checks persist counters/lockout despite the exception;
     * attempts during an active lockout do not extend it.
     * @param authentication username/password authentication request
     * @return authenticated token without the raw password
     * @throws BadCredentialsException for an unknown account
     * @throws PasswordLoginException for an incorrect/oversized password or active lockout
     */
    @Override
    @Transactional(noRollbackFor = AuthenticationException.class)
    public Authentication authenticate(Authentication authentication) {
        String supplied = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
        boolean validLength = supplied.getBytes(StandardCharsets.UTF_8).length <= 72;
        String candidate = validLength ? supplied : "invalid-oversized-password";
        var account = accounts.findForUpdateByUsername(Usernames.normalize(authentication.getName())).orElse(null);
        if (account == null) {
            passwords.matches(candidate, dummyHash);
            LOG.warn("Password authentication failed: unknown account: {}", authentication.getName());
            throw new BadCredentialsException("Invalid username or password");
        }
        var now = Instant.now();
        if (account.isLockedOut(now)) {
            passwords.matches(candidate, dummyHash);
            LOG.warn("Password authentication failed for user {}: account locked until {}",
                account.username(), account.passwordLockoutUntil());
            throw new PasswordLoginException(0, account.passwordLockoutUntil());
        }
        boolean matches = passwords.matches(candidate, account.passwordHash());
        if (!validLength || !matches) {
            var failed = accounts.save(account.passwordFailed(settings.passwordMaxAttempts(), settings.passwordLockoutDuration(), now));
            LOG.warn("Password authentication failed for user {}: {} attempts remaining",
                failed.username(), Math.max(0, settings.passwordMaxAttempts() - failed.passwordAttempts()));
            if (failed.isLockedOut(now)) {
                LOG.warn("Account locked for user {} until {}", failed.username(), failed.passwordLockoutUntil());
            }
            throw new PasswordLoginException(Math.max(0, settings.passwordMaxAttempts() - failed.passwordAttempts()), failed.passwordLockoutUntil());
        }
        var accepted = accounts.save(account.passwordAccepted());
        var principal = new AccountPrincipal(accepted);
        var result = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        result.setDetails(authentication.getDetails());
        LOG.info("Password authentication succeeded for user {}", accepted.username());
        return result;
    }

    /**
     * Reports support for username/password requests and their subclasses.
     * @param authentication requested token type
     * @return whether this provider handles that type
     */
    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
