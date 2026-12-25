package com.firefighters.auth;

/**
 * Editable profile and email-change state returned by {@link AccountManagement}; never contains password material.
 *
 * @param username canonical account identifier
 * @param title editable display title
 * @param email current account email, which is not necessarily verified
 * @param proposedEmail address awaiting initial or changed-email verification, or null
 * @param emailVerified whether the account has completed initial verification
 * @param emailConfirmation latest confirmation/cooldown metadata, or null when no pending token is available
 */
public record Profile(String username, String title, String email, String proposedEmail, boolean emailVerified,
        RegistrationStatus emailConfirmation) {}
