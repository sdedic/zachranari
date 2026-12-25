package com.firefighters.auth.rest;

import io.swagger.v3.oas.annotations.headers.Header;
import java.util.Map;
import com.firefighters.auth.ApiError;
import com.firefighters.auth.Confirmation;
import com.firefighters.auth.LoginState;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.SessionAuthentication;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

/**
 * Session-status and authenticated email-verification endpoints backed by {@link AccountManagement}.
 * Login/logout themselves are handled by the security filter chain.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AccountManagement accounts;
    private final SessionAuthentication sessions;

    public AuthController(AccountManagement accounts, SessionAuthentication sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    /**
     * Verifies the current account and returns HTTP 303 with Location /web/profile.
     * Initial verification establishes a new full session; confirmed-account email changes retain the existing session.
     * Security rejects anonymous requests with 401 and missing/invalid CSRF with 403.
     * @param confirmation supplied email code
     * @param authentication current account identity
     * @param request request whose session may be refreshed
     * @param response receives refreshed session/CSRF/remembered cookies after initial verification
     * @return redirect response after successful verification
     * @throws com.firefighters.auth.AccountException mapped to 400 for an unusable code,
     *     404 for a missing account, or 409 for conflicting account/address state
     */
    @AuthenticationRequired
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "303", description = "Email verified; continue to the profile page",
            headers = @Header(name = "Location", description = "Profile page after verification",
                schema = @Schema(type = "string")), content = @Content),
        @ApiResponse(responseCode = "400", description = "Invalid or expired confirmation code; malformed JSON or a missing body uses the framework error representation",
            content = @Content(mediaType = "application/json", schema = @Schema(anyOf = {ApiError.class, Map.class}))),
        @ApiResponse(responseCode = "404", description = "Current account no longer exists",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "Account or email state prevents verification",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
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

    /**
     * Returns HTTP 200 for anonymous, pending, and confirmed identities.
     * When CSRF is enabled, the surrounding security chain also makes its readable token cookie available.
     * @param authentication current identity, or null for anonymous callers
     * @return session state and applicable account identifiers
     */
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Anonymous, pending, or authenticated session state", useReturnTypeSchema = true)
    })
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
