package com.firefighters.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * HTTP representation of {@link Profile}, returned by the user-profile endpoint with resource links.
 *
 * @param userId resource identifier, currently identical to username
 * @param username canonical account name
 * @param title editable display title
 * @param email current account email
 * @param proposedEmail pending verification destination, or null
 * @param emailVerified initial-verification status
 * @param emailConfirmation latest confirmation metadata, or null
 * @param links related account-resource URLs
 */
public record UserProfile(String userId, String username, String title, String email, String proposedEmail,
        boolean emailVerified, RegistrationStatus emailConfirmation, Links links) {
    /**
     * Adds resource URLs to the service result without copying credentials or persistence versions.
     * @param profile service profile
     * @return HTTP view; the email-change link is omitted unless a verified account has a proposed address
     */
    public static UserProfile from(Profile profile) {
        String self = "/users/" + profile.username();
        return new UserProfile(profile.username(), profile.username(), profile.title(), profile.email(),
            profile.proposedEmail(), profile.emailVerified(), profile.emailConfirmation(),
            new Links(self, profile.emailVerified() && profile.proposedEmail() != null ? self + "/email-change" : null,
                self + "/confirmations"));
    }

    /**
     * Related URLs in a {@link UserProfile}; null links are omitted from JSON.
     * @param self user-profile URL
     * @param emailChange pending-change URL, or null
     * @param confirmations confirmation collection URL
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Links(String self, String emailChange, String confirmations) {}
}
