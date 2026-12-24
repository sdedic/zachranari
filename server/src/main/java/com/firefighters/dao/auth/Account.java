package com.firefighters.dao.auth;

import java.time.Duration;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.ReadOnlyProperty;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

@Table("accounts")
public record Account(@Id String username, String passwordHash, String email, boolean emailVerified,
        String proposedEmail, int passwordAttempts, Instant passwordLockoutUntil,
        int emailConfirmationAttempts, int passwordRecoveryAttempts, long credentialsVersion,
        @ReadOnlyProperty Instant createdAt, @Version Long version) {

    public static Account pending(String username, String passwordHash, String email) {
        return new Account(username, passwordHash, email, false, email, 0, null, 0, 0, 0, null, null);
    }

    public boolean isLockedOut(Instant now) {
        return passwordLockoutUntil != null && now.isBefore(passwordLockoutUntil);
    }

    public Account passwordFailed(int threshold, Duration duration, Instant now) {
        int failures = (passwordLockoutUntil != null && !isLockedOut(now) ? 0 : passwordAttempts) + 1;
        return withPassword(passwordHash, failures, failures >= threshold ? now.plus(duration) : null, credentialsVersion);
    }

    public Account passwordAccepted() {
        return withPassword(passwordHash, 0, null, credentialsVersion);
    }

    public Account resetPassword(String hash) {
        return withPassword(hash, 0, null, credentialsVersion + 1).withTokenAttempts(TokenPurpose.PASSWORD_RESET, 0);
    }

    private Account withPassword(String hash, int attempts, Instant lockedUntil, long generation) {
        return new Account(username, hash, email, emailVerified, proposedEmail, attempts, lockedUntil,
            emailConfirmationAttempts, passwordRecoveryAttempts, generation, createdAt, version);
    }

    public int tokenAttempts(TokenPurpose purpose) {
        return purpose == TokenPurpose.EMAIL_VERIFICATION ? emailConfirmationAttempts : passwordRecoveryAttempts;
    }

    public Account withTokenAttempts(TokenPurpose purpose, int attempts) {
        return new Account(username, passwordHash, email, emailVerified, proposedEmail, passwordAttempts, passwordLockoutUntil,
            purpose == TokenPurpose.EMAIL_VERIFICATION ? attempts : emailConfirmationAttempts,
            purpose == TokenPurpose.PASSWORD_RESET ? attempts : passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }

    public Account proposeEmail(String address) {
        return new Account(username, passwordHash, email, emailVerified, address, passwordAttempts, passwordLockoutUntil,
            0, passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }

    public Account confirmEmail() {
        return new Account(username, passwordHash, proposedEmail == null ? email : proposedEmail, true, null,
            passwordAttempts, passwordLockoutUntil, 0, passwordRecoveryAttempts, credentialsVersion, createdAt, version);
    }
}
