package com.firefighters.auth.rest;

import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.Map;
import com.firefighters.auth.ApiError;
import com.firefighters.auth.EmailChange;
import com.firefighters.auth.PasswordFailure;
import com.firefighters.auth.UserProfile;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.PasswordLoginException;
import com.firefighters.auth.ProfileUpdate;
import com.firefighters.auth.SessionAuthentication;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner-only profile and email-change HTTP resources using {@link AccountManagement}.
 * Profile reads allow pending sessions; profile mutations and email-change resources require the player role.
 */
@RestController
@AuthenticationRequired
@RequestMapping("/users/{userid}")
public class ProfileController {
    private final AccountManagement accounts;
    private final SessionAuthentication sessions;

    public ProfileController(AccountManagement accounts, SessionAuthentication sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    /**
     * Returns the signed-in owner's profile with HTTP 200 and no-store caching, including pending accounts.
     * Security returns 401 without a session.
     * @param userid requested account
     * @param authentication current identity
     * @param response receives cache-control headers
     * @return credential-free profile with resource links
     * @throws ResponseStatusException with 403 when requesting another account
     * @throws com.firefighters.auth.AccountException mapped to 404 for an unknown account
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Owner profile, including pending email state", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", ref = "#/components/responses/AccountNotFound")
    })
    @GetMapping
    @Operation(summary = "Get the signed-in user's profile and pending email change")
    public UserProfile profile(@PathVariable String userid, Authentication authentication, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        requireOwner(userid, authentication);
        return UserProfile.from(accounts.profile(userid));
    }

    /**
     * Updates an owner's confirmed account with HTTP 200 and refreshes this session after password replacement.
     * Security rejects anonymous/pending/non-CSRF-authorized mutations with 401/403 as applicable.
     * @param userid requested account
     * @param update replacement profile/email and optional password-change fields
     * @param authentication current identity
     * @param request session to retain after changing the password
     * @param response receives refreshed cookies when the password changes
     * @return updated profile; proposed email remains pending
     * @throws ResponseStatusException with 403 for another account
     * @throws com.firefighters.auth.AccountException mapped to 400 for invalid fields, 404 for an unknown account,
     *     409 for account/email conflicts, or 429 for email cooldown
     * @throws AuthenticationException handled locally as HTTP 400 when the current-password check fails
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Updated owner profile; email changes remain pending until verified", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "400", description = "Invalid fields (ApiError) or rejected current password (PasswordFailure); malformed JSON or a missing body uses the framework error representation",
            content = @Content(mediaType = "application/json", schema = @Schema(anyOf = {ApiError.class, PasswordFailure.class, Map.class}))),
        @ApiResponse(responseCode = "404", ref = "#/components/responses/AccountNotFound"),
        @ApiResponse(responseCode = "409", description = "Account state or email prevents the update",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "429", description = "Email confirmation resend cooldown is active",
            headers = @Header(name = "Retry-After", description = "Seconds until another code can be requested; present when cooldown metadata is available",
                schema = @Schema(type = "integer")),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping
    @Operation(summary = "Update title, request an email change, or change password",
        description = "Password changes require the current password and matching new passwords. Older sessions and remembered logins are revoked; this browser stays signed in. Email changes remain pending until confirmed.")
    public UserProfile update(@PathVariable String userid, @RequestBody ProfileUpdate update, Authentication authentication,
            HttpServletRequest request, HttpServletResponse response) {
        requireOwner(userid, authentication);
        var profile = accounts.updateProfile(userid, update);
        if (update.changesPassword()) sessions.establish(authentication.getName(), request, response);
        return UserProfile.from(profile);
    }

    /**
     * Returns the owner's pending email-change resource with HTTP 200 and no-store caching.
     * Security requires a confirmed player (401/403 on rejection).
     * @param userid requested account
     * @param authentication current identity
     * @param response receives cache-control headers
     * @return pending destination and optional latest confirmation metadata
     * @throws ResponseStatusException with 403 for another account or 404 when no verified pending change exists
     * @throws com.firefighters.auth.AccountException mapped to 404 for an unknown account
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Pending email change and latest confirmation metadata", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", description = "Account not found (ApiError), or no verified pending email change (framework error representation)",
            content = @Content(mediaType = "application/json", schema = @Schema(anyOf = {ApiError.class, Map.class})))
    })
    @GetMapping("/email-change")
    @Operation(summary = "Get the pending email change; returns 404 when none exists")
    public EmailChange emailChange(@PathVariable String userid,
            Authentication authentication, HttpServletResponse response) {
        requireOwner(userid, authentication);
        response.setHeader("Cache-Control", "no-store");
        var profile = accounts.profile(userid);
        if (!profile.emailVerified() || profile.proposedEmail() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No email change is pending.");
        }
        return new EmailChange(profile.proposedEmail(), profile.emailConfirmation());
    }

    /**
     * Cancels the owner's pending change with HTTP 204, including when no change is pending.
     * Security requires a confirmed player and valid CSRF header (401/403 on rejection).
     * @param userid requested account
     * @param authentication current identity
     * @throws ResponseStatusException with 403 for another account
     * @throws com.firefighters.auth.AccountException mapped to 404 for an unknown account or 409 for an unconfirmed account
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Email change cancelled, including when none was pending", content = @Content),
        @ApiResponse(responseCode = "404", ref = "#/components/responses/AccountNotFound"),
        @ApiResponse(responseCode = "409", description = "Account email is not confirmed",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @DeleteMapping("/email-change")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a pending email change, including its codes and queued emails",
        description = "Returns 204 even when no email change is pending.")
    public void cancel(@PathVariable String userid, Authentication authentication) {
        requireOwner(userid, authentication);
        accounts.cancelEmailChange(userid);
    }

    private static void requireOwner(String userid, Authentication authentication) {
        if (!userid.equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Maps rejected profile current-password checks to HTTP 400 without logging the browser out.
     * @param exception rejected password check, optionally carrying attempt/lockout details
     * @return contextual {@link PasswordFailure} response
     */
    @Hidden
    @ApiResponse(responseCode = "400", description = "Current password rejected; the browser remains signed in",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = PasswordFailure.class)))
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<PasswordFailure> passwordError(AuthenticationException exception) {
        var failure = exception instanceof PasswordLoginException details ? details : null;
        // The session remains authenticated: it was the current-password check that failed.
        return ResponseEntity.badRequest().body(new PasswordFailure("The current password was not accepted.",
            failure == null ? null : failure.remainingAttempts(), failure == null ? null : failure.lockoutUntil()));
    }
}
