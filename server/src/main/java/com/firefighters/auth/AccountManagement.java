package com.firefighters.auth;

/**
 * Account registration, profile changes, and credential-recovery operations used by the auth REST adapters.
 * Callers supply canonical usernames unless an operation explicitly documents normalization.
 * Email delivery is queued transactionally; these operations do not wait for SMTP.
 *
 * @see Profile
 * @see ProfileUpdate
 * @see AccountException
 */
public interface AccountManagement {
    /**
     * Lists unexpired email-verification tokens for the current proposed address, newest first.
     * @param username canonical account identifier
     * @return confirmation metadata; empty when none is active
     * @throws AccountException with NOT_FOUND if the account does not exist
     */
    java.util.List<RegistrationStatus> confirmations(String username);
    /**
     * Queues another code for the account's pending initial/replacement email; earlier valid codes remain usable.
     * @param username canonical account identifier
     * @return metadata for the newly issued code
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT without a pending address,
     *     or TOO_MANY_REQUESTS while the resend cooldown is active
     */
    RegistrationStatus requestConfirmation(String username);
    /**
     * Confirms the proposed email using any active matching verification code and revokes verification/recovery tokens.
     * Incorrect-code attempt updates survive an AccountException; initial verification does not itself establish an HTTP session.
     * @param username canonical account identifier
     * @param code raw code, stripped and compared case-insensitively
     * @return true for initial registration completion; false for a confirmed account's email change
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT for no pending change/address collision,
     *     or INVALID_CODE for an incorrect, expired, missing, or attempt-limited code
     */
    boolean verifyEmail(String username, String code);
    /**
     * Creates a pending account, an empty profile, a verification token, and its queued email atomically.
     * Does not establish a session or send SMTP synchronously.
     * @param username name normalized by {@link Usernames#normalize(String)} before policy validation
     * @param password raw password, at least 12 characters and at most 72 UTF-8 bytes
     * @param email valid address normalized to lowercase after stripping
     * @throws AccountException with INVALID_INPUT for invalid fields or CONFLICT for an occupied username/email
     */
    void register(String username, String password, String email);
    /**
     * Looks up the latest initial-verification token, including an expired token still relevant to cooldowns.
     * @param username canonical account identifier
     * @return metadata, or null when the account is absent, already confirmed, or has no token
     */
    RegistrationStatus registrationStatus(String username);
    /**
     * Queues another initial-verification code for a pending account, retaining earlier valid codes.
     * @param username canonical account identifier
     * @return metadata for the newly issued code
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT for an already confirmed account,
     *     or TOO_MANY_REQUESTS during the resend cooldown
     */
    RegistrationStatus resendEmailConfirmation(String username);
    /**
     * Completes initial registration using a verification code; does not establish an HTTP session.
     * Incorrect-code attempt updates survive an AccountException.
     * @param username canonical account identifier
     * @param code raw code, stripped and compared case-insensitively
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT for an already confirmed account/address collision,
     *     or INVALID_CODE for an unusable code or exhausted attempts
     */
    void confirmEmail(String username, String code);
    /**
     * Queues recovery to the current verified address when eligible and outside its issuance cooldown.
     * Unknown, unverified, and throttled accounts return normally without revealing which condition applied.
     * @param username account name, normalized before lookup
     */
    void requestPasswordRecovery(String username);
    /**
     * Replaces a confirmed account's password using any active recovery code for its current verified address.
     * Clears password lockout, revokes recovery tokens/remembered logins, and increments the session credential generation.
     * Incorrect-code attempt updates survive an AccountException.
     * @param username account name, normalized before lookup
     * @param code raw recovery code, stripped and compared case-insensitively
     * @param newPassword raw replacement subject to the registration password policy
     * @throws AccountException with INVALID_INPUT for an invalid password, or INVALID_CODE for an unknown/unverified
     *     account, unusable code, wrong destination/purpose, or exhausted attempts
     */
    void resetPassword(String username, String code, String newPassword);
    /**
     * Combines editable profile data with the account's email and latest pending-verification metadata.
     * @param username canonical account identifier
     * @return credential-free profile, also available before initial confirmation
     * @throws AccountException with NOT_FOUND if the account does not exist
     */
    Profile profile(String username);
    /**
     * Updates a confirmed account's title, optionally proposes an email, and optionally replaces its password.
     * A new email remains pending; password replacement revokes remembered logins/recovery tokens and invalidates older sessions.
     * Rejected current-password checks persist their attempt/lockout changes while profile edits remain unapplied.
     * @param username canonical account identifier
     * @param update required title/email and optional password-change fields
     * @return resulting profile; a pending email has not yet replaced the current address
     * @throws AccountException with NOT_FOUND for an unknown account, INVALID_INPUT for invalid fields/password confirmation,
     *     CONFLICT for an unconfirmed account/address collision, or TOO_MANY_REQUESTS for email-issuance cooldown
     * @throws org.springframework.security.core.AuthenticationException if the current-password check fails or the account is locked
     */
    Profile updateProfile(String username, ProfileUpdate update);
    /**
     * Confirms a verified account's pending replacement email and revokes verification/recovery tokens.
     * Incorrect-code attempt updates survive an AccountException.
     * @param username canonical account identifier
     * @param code raw verification code, stripped and compared case-insensitively
     * @return profile after the address is replaced
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT for an unconfirmed account,
     *     missing pending change, or address collision, or INVALID_CODE for an unusable code/attempt limit
     */
    Profile confirmEmailChange(String username, String code);
    /**
     * Queues another code for a verified account's pending replacement address; earlier codes remain valid.
     * @param username canonical account identifier
     * @return profile with the latest confirmation metadata
     * @throws AccountException with NOT_FOUND for an unknown account, CONFLICT for an unconfirmed account/no pending change,
     *     or TOO_MANY_REQUESTS during the resend cooldown
     */
    Profile resendEmailChange(String username);
    /**
     * Clears a verified account's proposed address and revokes all queued verification emails/codes.
     * Repeated cancellation is permitted when no change is pending; unrelated recovery tokens are retained.
     * @param username canonical account identifier
     * @return profile without a proposed address
     * @throws AccountException with NOT_FOUND for an unknown account or CONFLICT for an unconfirmed account
     */
    Profile cancelEmailChange(String username);
}
