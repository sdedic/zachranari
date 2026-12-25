package com.firefighters.auth.spring;

import com.firefighters.auth.PasswordFailure;
import com.firefighters.auth.PasswordLoginException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the HTTP 401 {@link PasswordFailure} response for rejected form logins, without caching it.
 */
@Component
public class LoginFailureHandler implements AuthenticationFailureHandler {
    private final JsonMapper json;

    public LoginFailureHandler(JsonMapper json) { this.json = json; }

    /**
     * {@inheritDoc}
     * Returns HTTP 401 with {@link PasswordFailure}, preserving known-account counters and using null details otherwise.
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        var details = exception instanceof PasswordLoginException failure ? failure : null;
        var error = new PasswordFailure("Invalid username or password",
            details == null ? null : details.remainingAttempts(), details == null ? null : details.lockoutUntil());
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(response.getOutputStream(), error);
    }
}
