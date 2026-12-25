package com.firefighters.auth.impl;

import com.firefighters.auth.Confirmation;
import com.firefighters.auth.LoginState;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.SessionAuthentication;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AccountManagement accounts;
    private final SessionAuthentication sessions;

    public AuthController(AccountManagement accounts, SessionAuthentication sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    @PostMapping("/me/verify")
    @ResponseStatus(HttpStatus.SEE_OTHER)
    @Operation(summary = "Verify the current user's initial email or pending email change",
        description = "Accepts any eligible code for the current pending address. Initial verification establishes full authentication. Returns 303 to the profile page.")
    public ResponseEntity<Void> verify(
            @RequestBody Confirmation confirmation,
            Authentication authentication, HttpServletRequest request,
            HttpServletResponse response) {
        if (accounts.verifyEmail(authentication.getName(), confirmation.token())) {
            sessions.establish(authentication.getName(), request, response);
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/web/profile")).build();
    }

    @GetMapping("/me")
    @Operation(summary = "Check login or pending email confirmation",
        description = "Initializes the XSRF-TOKEN cookie. Returns only session state, username and user ID. Pending accounts obtain confirmation details from /users/{userid}/confirmations.")
    public LoginState me(Authentication authentication) {
        if (authentication == null) return new LoginState(LoginState.State.ANONYMOUS, null);
        boolean player = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_PLAYER"));
        String username = authentication.getName();
        return new LoginState(player ? LoginState.State.AUTHENTICATED : LoginState.State.REGISTRATION_PENDING, username);
    }
}
