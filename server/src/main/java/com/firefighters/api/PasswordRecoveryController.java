package com.firefighters.api;

import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.AccountException;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users/{userid}/password-recovery")
public class PasswordRecoveryController {
    private final AccountManagement recovery;

    public PasswordRecoveryController(AccountManagement recovery) { this.recovery = recovery; }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a password recovery email",
        description = "Always returns 202, including unknown accounts and resend cooldowns. Sends only to a verified current email. Available during password lockout. Requires the CSRF cookie/header pair.")
    public void request(@PathVariable String userid) { recovery.requestPasswordRecovery(userid); }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reset a password using a recovery code",
        description = "Accepts any unexpired password recovery code for this account and current verified email. Clears password lockout, invalidates all recovery codes, remembered logins and existing sessions. Log in with the new password afterward. Requires the CSRF cookie/header pair.")
    public void reset(@PathVariable String userid, @RequestBody ResetRequest request) { recovery.resetPassword(userid, request.token(), request.password()); }

    @ExceptionHandler(AccountException.class)
    public ResponseEntity<Error> error(AccountException exception) {
        return ResponseEntity.status(AccountErrorResponses.status(exception)).body(new Error(exception.getMessage()));
    }

    public record ResetRequest(String token, String password) {}
    public record Error(String message) {}
}
