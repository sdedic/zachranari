package com.firefighters.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginState(State state, String username, String userId) {
    public LoginState(State state, String username) { this(state, username, username); }
    @Schema(name = "AuthenticationState", enumAsRef = true)
    public enum State { ANONYMOUS, REGISTRATION_PENDING, AUTHENTICATED }
}
