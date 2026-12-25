package com.firefighters.auth.dao;

import java.time.Duration;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Credential-bearing accounts row used by {@link com.firefighters.auth.AccountManagement} and authentication adapters.
 * Transition methods return copies; the caller persists them. Do not expose this record as an HTTP response.
 *
 * @param username canonical primary key
 * @param passwordHash encoded password; never expose or log
 * @param email current account address
 * @param emailVerified whether initial address confirmation completed
 * @param proposedEmail pending initial/replacement address, or null
 * @param passwordAttempts consecutive unsuccessful password checks
 * @param passwordLockoutUntil lockout expiry, or null
 * @param emailConfirmationAttempts shared incorrect-code count for email verification
 * @param passwordRecoveryAttempts shared incorrect-code count for password recovery
 * @param credentialsVersion generation incremented on password replacement to invalidate older sessions
 * @param createdAt database-maintained creation instant; null before insertion
 * @param version optimistic-lock version; null denotes a new row
 */
@Table("accounts")
public record Account(@Id String username, String passwordHash, String email, boolean emailVerified,
        String proposedEmail, int passwordAttempts, Instant passwordLockoutUntil,
        int emailConfirmationAttempts, int passwordRecoveryAttempts, long credentialsVersion,
        @ReadOnlyProperty Instant createdAt, @Version Long version) {

    /**
     * Creates an unverified account copy with zeroed counters and no persistence version.
     * @param username canonical account name
     * @param passwordHash already encoded password
     * @param email initial current/proposed address
     * @return unsaved account; raw passwords must not be supplied here
     */
    public static Account pending(String username, String passwordHash, String email) {
        return new Account(username, passwordHash, email, false, email, 0, null, 0, 0, 0, null, null);
    }

    /**
     * Checks the exclusive end of the current password lockout.
     * @param now instant to compare
     * @return true only while a non-null lockout expiry is strictly later than now
     */
    public boolean isLockedOut(Instant now) {
        return passwordLockoutUntil != null && now.isBefore(passwordLockoutUntil);
    }

    /**
     * Returns a copy with one more failure, starting a lockout when the threshold is reached.
     * An expired prior lockout starts a new failure streak; callers prevent attempts during an active lockout.
     * @param threshold consecutive failures that trigger lockout
     * @param duration new lockout duration
     * @param now attempt instant
     * @return updated unsaved account
     */
    public Account passwordFailed(int threshold, Duration duration, Instant now) {
        int failures = (passwordLockoutUntil != null && !isLockedOut(now) ? 0 : passwordAttempts) + 1;
        return withPassword(passwordHash, failures, failures >= threshold ? now.plus(duration) : null, credentialsVersion);
    }

    /**
     * Returns a copy with password-failure count and lockout cleared; does not change credential generation.
     * @return updated unsaved account
     */
    public Account passwordAccepted() {
        return withPassword(passwordHash, 0, null, credentialsVersion);
    }

    /**
     * Replaces the encoded password, clears password/recovery attempts, and increments credential generation.
     * Token revocation is performed separately by the account service.
     * @param hash already encoded replacement password
     * @return updated unsaved account
     */
    public Account resetPassword(String hash) {
        return withPassword(hash, 0, null, credentialsVersion + 1).withTokenAttempts(TokenPurpose.PASSWORD_RESET, 0);
    }

    private Account withPassword(String hash, int attempts, Instant lockedUntil, long generation) {
        return new Account(username, hash, email, emailVerified, proposedEmail, attempts, lockedUntil,
            emailConfirmationAttempts, passwordRecoveryAttempts, generation, createdAt, version);
    }

    /**
     * Reads the account-wide attempt counter shared by all codes of one purpose.
     * @param purpose verification or recovery purpose
     * @return corresponding incorrect-code count
     */
    public int tokenAttempts(TokenPurpose purpose) {
        return purpose == TokenPurpose.EMAIL_VERIFICATION ? emailConfirmationAttempts : passwordRecoveryAttempts;
    }

    /**
     * Returns a copy with the selected token-attempt counter replaced.
     * @param purpose verification or recovery purpose
     * @param attempts replacement count
     * @return updated unsaved account
     */
    public Account withTokenAttempts(TokenPurpose purpose, int attempts) {
        return new Account(username, passwordHash, email, emailVerified, proposedEmail, passwordAttempts, passwordLockoutUntil,
            purpose == TokenPurpose.EMAIL_VERIFICATION ? attempts : emailConfirmationAttempts,
            purpose == TokenPurpose.PASSWORD_RESET ? attempts : passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }

    /**
     * Replaces the proposed address and clears email-verification attempts without changing the current email.
     * @param address pending address, or null to cancel
     * @return updated unsaved account
     */
    public Account proposeEmail(String address) {
        return new Account(username, passwordHash, email, emailVerified, address, passwordAttempts, passwordLockoutUntil,
            0, passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }

    /**
     * Adopts the proposed address if present, marks email verified, and clears the proposal/verification attempts.
     * @return updated unsaved account; token revocation remains the service's responsibility
     */
    public Account confirmEmail() {
        return new Account(username, passwordHash, proposedEmail == null ? email : proposedEmail, true, null,
            passwordAttempts, passwordLockoutUntil, 0, passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }
}
