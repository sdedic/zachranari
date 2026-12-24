package com.firefighters.api;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginState(State state, String username, String userId) {
    public LoginState(State state, String username) { this(state, username, username); }
    public enum State { ANONYMOUS, REGISTRATION_PENDING, AUTHENTICATED }
}
