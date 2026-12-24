package com.firefighters.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.firefighters.auth.Profile;
import com.firefighters.auth.RegistrationStatus;

/** HTTP representation of a user profile and links to related resources. */
public record UserProfile(String userId, String username, String title, String email, String proposedEmail,
        boolean emailVerified, RegistrationStatus emailConfirmation, Links links) {
    public static UserProfile from(Profile profile) {
        String self = "/users/" + profile.username();
        return new UserProfile(profile.username(), profile.username(), profile.title(), profile.email(),
            profile.proposedEmail(), profile.emailVerified(), profile.emailConfirmation(),
            new Links(self, profile.emailVerified() && profile.proposedEmail() != null ? self + "/email-change" : null,
                self + "/confirmations"));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Links(String self, String emailChange, String confirmations) {}
}
