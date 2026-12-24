package com.firefighters.auth.spring;

import com.firefighters.auth.PasswordLoginException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class LoginFailureHandler implements AuthenticationFailureHandler {
    private final JsonMapper json;

    public LoginFailureHandler(JsonMapper json) { this.json = json; }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        var details = exception instanceof PasswordLoginException failure ? failure : null;
        var error = new LoginFailure("Invalid username or password",
            details == null ? null : details.remainingAttempts(), details == null ? null : details.lockoutUntil());
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        json.writeValue(response.getOutputStream(), error);
    }

    public record LoginFailure(String message, Integer remainingAttempts, Instant lockoutUntil) {}
}
