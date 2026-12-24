package com.firefighters.api;

import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.PasswordLoginException;
import com.firefighters.auth.ProfileUpdate;
import com.firefighters.auth.SessionAuthentication;
import io.swagger.v3.oas.annotations.Operation;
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

@RestController
@RequestMapping("/users/{userid}")
public class ProfileController {
    private final AccountManagement accounts;
    private final SessionAuthentication sessions;

    public ProfileController(AccountManagement accounts, SessionAuthentication sessions) {
        this.accounts = accounts;
        this.sessions = sessions;
    }

    @GetMapping
    @Operation(summary = "Get the signed-in user's profile and pending email change")
    public UserProfile profile(@PathVariable String userid, Authentication authentication, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        requireOwner(userid, authentication);
        return UserProfile.from(accounts.profile(userid));
    }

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

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<PasswordError> passwordError(AuthenticationException exception) {
        var failure = exception instanceof PasswordLoginException details ? details : null;
        // The session remains authenticated: it was the current-password check that failed.
        return ResponseEntity.badRequest().body(new PasswordError("The current password was not accepted.",
            failure == null ? null : failure.remainingAttempts(), failure == null ? null : failure.lockoutUntil()));
    }

    public record EmailChange(String email, com.firefighters.auth.RegistrationStatus confirmation) {}

    public record PasswordError(String message, Integer remainingAttempts, java.time.Instant lockoutUntil) {}
}
