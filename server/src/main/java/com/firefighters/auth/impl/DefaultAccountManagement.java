package com.firefighters.auth.impl;

import com.firefighters.auth.AccountException;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.RegistrationStatus;
import com.firefighters.auth.Profile;
import com.firefighters.auth.ProfileUpdate;
import com.firefighters.auth.Usernames;
import com.firefighters.auth.spring.PasswordAuthenticationProvider;
import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.dao.AccountToken;
import com.firefighters.auth.dao.AccountTokenRepository;
import com.firefighters.auth.dao.PersistentLoginRepository;
import com.firefighters.auth.dao.TokenPurpose;
import com.firefighters.auth.dao.RegistrationEmail;
import com.firefighters.auth.dao.RegistrationEmailRepository;
import com.firefighters.auth.dao.AccountProfile;
import com.firefighters.auth.dao.AccountProfileRepository;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.data.relational.core.conversion.DbActionExecutionException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional implementation of {@link AccountManagement}; coordinates accounts, tokens, profiles, and email jobs.
 * Account write locks serialize token issuance, verification, and credential changes.
 */
@Service
class DefaultAccountManagement implements AccountManagement {
    private static final Logger LOG = LoggerFactory.getLogger(DefaultAccountManagement.class);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final AccountRepository accounts;
    private final AccountTokenRepository tokens;
    private final RegistrationEmailRepository emails;
    private final PersistentLoginRepository logins;
    private final JdbcAggregateOperations aggregates;
    private final PasswordEncoder passwords;
    private final RegistrationProperties registration;
    private final PasswordRecoveryProperties recovery;
    private final AccountProfileRepository profiles;
    private final PasswordAuthenticationProvider authentication;

    DefaultAccountManagement(AccountRepository accounts, AccountTokenRepository tokens, RegistrationEmailRepository emails,
            PersistentLoginRepository logins, JdbcAggregateOperations aggregates, PasswordEncoder passwords,
            RegistrationProperties registration, PasswordRecoveryProperties recovery,
            AccountProfileRepository profiles, PasswordAuthenticationProvider authentication) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.emails = emails;
        this.logins = logins;
        this.aggregates = aggregates;
        this.passwords = passwords;
        this.registration = registration;
        this.recovery = recovery;
        this.profiles = profiles;
        this.authentication = authentication;
    }

    @Transactional
    @Override
    public void register(String username, String password, String email) {
        String address = validateEmail(email);
        String name = createAccount(username, password, address);
        profiles.save(new AccountProfile(name, "", null));
        var account = accounts.findForUpdateByUsername(name).orElseThrow();
        issue(account, TokenPurpose.EMAIL_VERIFICATION, address, prepare());
        LOG.info("Account created for user {}; email confirmation pending", name);
    }

    private String validateEmail(String email) {
        String address = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        try {
            if (address.isEmpty() || address.length() > 254 || address.chars().anyMatch(Character::isWhitespace)) {
                throw new AddressException();
            }
            var parsed = new InternetAddress(address, true);
            parsed.validate();
            if (!parsed.getAddress().equals(address)) throw new AddressException();
        } catch (AddressException ex) {
            throw new AccountException(AccountException.Reason.INVALID_INPUT, "Enter a valid email address.");
        }
        return address;
    }

    @Transactional(readOnly = true)
    @Override
    public RegistrationStatus registrationStatus(String username) {
        return accounts.findById(username).filter(account -> !account.emailVerified())
            .map(account -> status(account, latest(username, TokenPurpose.EMAIL_VERIFICATION))).orElse(null);
    }

    @Transactional(readOnly = true)
    @Override
    public java.util.List<RegistrationStatus> confirmations(String username) {
        var account = accounts.findById(username)
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Account not found."));
        return tokens.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())
            .stream().filter(token -> token.targetEmail().equals(account.proposedEmail()))
            .sorted(java.util.Comparator.comparing(AccountToken::issuedAt).reversed())
            .map(token -> status(account, token)).toList();
    }

    @Transactional
    @Override
    public RegistrationStatus requestConfirmation(String username) {
        var account = accounts.findForUpdateByUsername(username)
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Account not found."));
        if (account.proposedEmail() == null) {
            throw new AccountException(AccountException.Reason.CONFLICT, "No email confirmation is pending.");
        }
        requireResendAllowed(account);
        return status(account, issue(account, TokenPurpose.EMAIL_VERIFICATION, account.proposedEmail(), prepare()));
    }

    /** Returns whether this verification completed initial registration. */
    @Transactional(noRollbackFor = AccountException.class)
    @Override
    public boolean verifyEmail(String username, String code) {
        var account = accounts.findForUpdateByUsername(username)
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Account not found."));
        if (account.proposedEmail() == null) {
            throw new AccountException(AccountException.Reason.CONFLICT, "No email confirmation is pending.");
        }
        completeEmailConfirmation(account, code);
        return !account.emailVerified();
    }

    private RegistrationStatus status(Account account, AccountToken token) {
        if (token == null) return null;
        long seconds = Math.max(0, (Duration.between(Instant.now(), token.resendAvailableAt()).toMillis() + 999) / 1000);
        return new RegistrationStatus(account.username(), account.proposedEmail(), token.expiresAt(), token.resendAvailableAt(), seconds);
    }

    private Account lockPendingAccount(String username) {
        var account = accounts.findForUpdateByUsername(username)
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Registration not found."));
        if (account.emailVerified()) {
            throw new AccountException(AccountException.Reason.CONFLICT, "This email is already confirmed. Log in again.");
        }
        return account;
    }

    @Transactional
    @Override
    public RegistrationStatus resendEmailConfirmation(String username) {
        var account = lockPendingAccount(username);
        requireResendAllowed(account);
        return status(account, issue(account, TokenPurpose.EMAIL_VERIFICATION, account.proposedEmail(), prepare()));
    }

    private void requireResendAllowed(Account account) {
        String username = account.username();
        var current = status(account, latest(username, TokenPurpose.EMAIL_VERIFICATION));
        if (current != null && current.resendAfterSeconds() > 0) {
            LOG.warn("Token issuance requested before permitted time for user {}: purpose={}, availableAt={}",
                account.username(), TokenPurpose.EMAIL_VERIFICATION, current.resendAvailableAt());
            throw new AccountException(AccountException.Reason.TOO_MANY_REQUESTS, "Please wait before requesting another code.", current);
        }
    }

    @Transactional(noRollbackFor = AccountException.class)
    @Override
    public void confirmEmail(String username, String token) {
        var account = lockPendingAccount(username);
        completeEmailConfirmation(account, token);
    }

    private void completeEmailConfirmation(Account account, String token) {
        String username = account.username();
        requireEmailAvailable(account.proposedEmail(), username);
        String error = verify(account, TokenPurpose.EMAIL_VERIFICATION, token);
        if (error != null) throw new AccountException(AccountException.Reason.INVALID_CODE, error,
            status(account, latest(username, TokenPurpose.EMAIL_VERIFICATION)));
        accounts.save(account.confirmEmail());
        revoke(username, TokenPurpose.EMAIL_VERIFICATION);
        // Recovery tokens addressed to the previous address cannot survive an email change.
        revoke(username, TokenPurpose.PASSWORD_RESET);
        LOG.info("Email confirmed for user {}", account.username());
    }

    private void requireEmailAvailable(String email, String username) {
        if (accounts.findByEmail(email).filter(account -> !account.username().equals(username)).isPresent()) {
            throw new AccountException(AccountException.Reason.CONFLICT, "That email is already in use.");
        }
    }

    private Account confirmedAccount(String username, boolean lock) {
        var account = (lock ? accounts.findForUpdateByUsername(username) : accounts.findById(username))
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Account not found."));
        if (!account.emailVerified()) {
            throw new AccountException(AccountException.Reason.CONFLICT, "Confirm your email before editing your profile.");
        }
        return account;
    }

    private Account pendingEmailChange(String username) {
        var account = confirmedAccount(username, true);
        if (account.proposedEmail() == null) {
            throw new AccountException(AccountException.Reason.CONFLICT, "No email change is pending.");
        }
        return account;
    }

    @Transactional(readOnly = true)
    @Override
    public Profile profile(String username) {
        var account = accounts.findById(username)
            .orElseThrow(() -> new AccountException(AccountException.Reason.NOT_FOUND, "Account not found."));
        var profile = profiles.findById(username).orElseThrow();
        return new Profile(username, profile.title(), account.email(), account.proposedEmail(), account.emailVerified(),
            account.proposedEmail() == null ? null : status(account, latest(username, TokenPurpose.EMAIL_VERIFICATION)));
    }

    @Transactional(noRollbackFor = AuthenticationException.class)
    @Override
    public Profile updateProfile(String username, ProfileUpdate update) {
        if (update.title() == null || update.title().length() > 120) {
            throw new AccountException(AccountException.Reason.INVALID_INPUT, "Use a title of at most 120 characters.");
        }
        String email = validateEmail(update.email());
        var account = confirmedAccount(username, true);
        boolean changeEmail = !email.equals(account.email()) && !email.equals(account.proposedEmail());
        if (changeEmail) {
            requireEmailAvailable(email, username);
            requireResendAllowed(account);
        }
        if (update.changesPassword()) {
            validatePassword(update.password());
            if (!update.password().equals(update.passwordConfirmation())) {
                throw new AccountException(AccountException.Reason.INVALID_INPUT, "The new passwords do not match.");
            }
            authentication.authenticate(new UsernamePasswordAuthenticationToken(username, update.currentPassword()));
            // Password verification updates the account's attempt counters and optimistic version.
            account = accounts.findById(username).orElseThrow();
            account = accounts.save(account.resetPassword(passwords.encode(update.password())));
            revoke(username, TokenPurpose.PASSWORD_RESET);
            logins.deleteByUsername(username);
            LOG.info("Password changed for user {}", username);
        }
        var profile = profiles.findById(username).orElseThrow();
        profiles.save(profile.withTitle(update.title()));
        if (changeEmail) {
            revoke(username, TokenPurpose.EMAIL_VERIFICATION);
            account = accounts.save(account.proposeEmail(email));
            issue(account, TokenPurpose.EMAIL_VERIFICATION, email, prepare());
            LOG.info("Email change requested for user {}", username);
        }
        return profile(username);
    }

    @Transactional(noRollbackFor = AccountException.class)
    @Override
    public Profile confirmEmailChange(String username, String code) {
        completeEmailConfirmation(pendingEmailChange(username), code);
        return profile(username);
    }

    @Transactional
    @Override
    public Profile resendEmailChange(String username) {
        var account = pendingEmailChange(username);
        requireResendAllowed(account);
        issue(account, TokenPurpose.EMAIL_VERIFICATION, account.proposedEmail(), prepare());
        return profile(username);
    }

    @Transactional
    @Override
    public Profile cancelEmailChange(String username) {
        var account = confirmedAccount(username, true);
        accounts.save(account.proposeEmail(null));
        revoke(username, TokenPurpose.EMAIL_VERIFICATION);
        LOG.info("Email change cancelled for user {}", username);
        return profile(username);
    }

    private String createAccount(String username, String password, String email) {
        var normalized = Usernames.normalize(username);
        if (!normalized.matches("[a-z0-9_]{3,40}")) {
            throw new AccountException(AccountException.Reason.INVALID_INPUT,
                "Use 3–40 letters, numbers or underscores for your username.");
        }
        validatePassword(password);
        try {
            accounts.save(Account.pending(normalized, passwords.encode(password), email));
        } catch (DuplicateKeyException | DbActionExecutionException ex) {
            // Repository saves wrap database constraint failures in an aggregate exception.
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof DuplicateKeyException) {
                    throw new AccountException(AccountException.Reason.CONFLICT, "That username or email is already in use.");
                }
            }
            throw ex;
        }
        return normalized;
    }

    private static void validatePassword(String password) {
        // Reject inputs beyond BCrypt's 72-byte limit rather than truncating them.
        if (password == null || password.length() < 12
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new AccountException(AccountException.Reason.INVALID_INPUT,
                "Use a password of at least 12 characters and at most 72 UTF-8 bytes.");
        }
    }

    @Transactional
    @Override
    public void requestPasswordRecovery(String username) {
        // Every request performs the same code-generation/hash work, including unknown accounts and cooldowns.
        var prepared = prepare();
        var account = accounts.findForUpdateByUsername(Usernames.normalize(username)).orElse(null);
        if (account == null || !account.emailVerified() || account.email() == null) return;
        issue(account, TokenPurpose.PASSWORD_RESET, account.email(), prepared);
    }

    @Transactional(noRollbackFor = AccountException.class)
    @Override
    public void resetPassword(String username, String token, String password) {
        validatePassword(password);
        var account = accounts.findForUpdateByUsername(Usernames.normalize(username)).orElse(null);
        if (account == null || !account.emailVerified()
                || verify(account, TokenPurpose.PASSWORD_RESET, token) != null) {
            throw new AccountException(AccountException.Reason.INVALID_CODE, "Invalid or expired recovery code. Request a new code.");
        }
        accounts.save(account.resetPassword(passwords.encode(password)));
        revoke(account.username(), TokenPurpose.PASSWORD_RESET);
        logins.deleteByUsername(account.username());
    }

    // Recovery prepares a code even for unknown accounts, to avoid a fast existence check.
    private PreparedToken prepare() {
        var code = new StringBuilder();
        for (int i = 0; i < 10; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return new PreparedToken(code.toString(), passwords.encode(code));
    }

    private record PreparedToken(String value, String hash) {
        @Override public String toString() { return "PreparedToken[redacted]"; }
    }

    // Callers hold the account row lock for every issuance/verification operation.
    private AccountToken issue(Account account, TokenPurpose purpose, String email, PreparedToken prepared) {
        var now = Instant.now();
        var latest = latest(account.username(), purpose);
        if (latest != null && now.isBefore(latest.resendAvailableAt())) {
            LOG.warn("Token issuance requested before permitted time for user {}: purpose={}, availableAt={}",
                account.username(), purpose, latest.resendAvailableAt());
            return null;
        }
        Duration lifetime = purpose == TokenPurpose.EMAIL_VERIFICATION ? registration.tokenLifetime() : recovery.tokenLifetime();
        Duration delay = purpose == TokenPurpose.EMAIL_VERIFICATION ? registration.resendDelay() : recovery.resendDelay();
        var token = new AccountToken(prepared.hash(), account.username(), purpose, email, now, now.plus(lifetime), now.plus(delay));
        // Check the cooldown before pruning. In particular, expiry must not bypass a longer cooldown.
        for (var previous : tokens.findByUsernameAndPurpose(account.username(), purpose)) {
            if (!now.isBefore(previous.expiresAt()) && !now.isBefore(previous.resendAvailableAt())) tokens.delete(previous);
        }
        aggregates.insert(token);
        accounts.save(account.withTokenAttempts(purpose, 0));
        emails.save(RegistrationEmail.pending(account.username(), email, prepared.value(), prepared.hash(), token.expiresAt(), purpose));
        LOG.info("{} token queued for email delivery for user {}: purpose={}",
            latest == null ? "Initial" : "Resent", account.username(), purpose);
        return token;
    }

    private AccountToken latest(String username, TokenPurpose purpose) {
        return tokens.findFirstByUsernameAndPurposeOrderByIssuedAtDescExpiresAtDescTokenHashAsc(username, purpose).orElse(null);
    }

    private String verify(Account account, TokenPurpose purpose, String supplied) {
        int maximum = purpose == TokenPurpose.EMAIL_VERIFICATION ? registration.maxAttempts() : recovery.maxAttempts();
        if (account.tokenAttempts(purpose) >= maximum) return "Too many incorrect codes. Request a new code.";
        String target = purpose == TokenPurpose.EMAIL_VERIFICATION ? account.proposedEmail() : account.email();
        var active = tokens.findByUsernameAndPurposeAndExpiresAtAfter(account.username(), purpose, Instant.now()).stream()
            .filter(token -> token.targetEmail().equals(target)).toList();
        if (active.isEmpty()) return "This code has expired. Request a new code.";
        String code = supplied == null ? "" : supplied.strip().toUpperCase(Locale.ROOT);
        if (code.length() == 10 && active.stream().anyMatch(token -> passwords.matches(code, token.tokenHash()))) return null;
        int attempts = account.tokenAttempts(purpose) + 1;
        accounts.save(account.withTokenAttempts(purpose, attempts));
        return attempts >= maximum ? "Too many incorrect codes. Request a new code." : "That confirmation code is incorrect.";
    }

    private void revoke(String username, TokenPurpose purpose) {
        tokens.deleteByUsernameAndPurpose(username, purpose);
        emails.deleteByUsernameAndPurpose(username, purpose);
    }
}
