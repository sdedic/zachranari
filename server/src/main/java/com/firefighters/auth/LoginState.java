package com.firefighters.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Session snapshot returned by GET /auth/me; anonymous responses omit null identity fields.
 *
 * @param state anonymous, restricted-registration, or confirmed-player state
 * @param username canonical signed-in name, or null for anonymous callers
 * @param userId resource identifier, currently username, or null for anonymous callers
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginState(State state, String username, String userId) {
    public LoginState(State state, String username) { this(state, username, username); }
    /**
     * Session privilege state used by GET /auth/me and the client route guard.
     */
    @Schema(name = "AuthenticationState", enumAsRef = true)
    public enum State { ANONYMOUS, REGISTRATION_PENDING, AUTHENTICATED }
}
