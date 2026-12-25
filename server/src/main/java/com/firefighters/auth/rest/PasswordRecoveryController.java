package com.firefighters.auth.rest;

import java.util.Map;
import com.firefighters.auth.ApiError;
import com.firefighters.auth.Error;
import com.firefighters.auth.ResetRequest;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.AccountException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Anonymous, CSRF-protected recovery endpoints backed by {@link AccountManagement}.
 * Recovery requests do not disclose account existence or cooldown state.
 */
@RestController
@RequestMapping("/users/{userid}/password-recovery")
public class PasswordRecoveryController {
    private final AccountManagement recovery;

    public PasswordRecoveryController(AccountManagement recovery) { this.recovery = recovery; }

    /**
     * Returns HTTP 202 after requesting recovery; unknown/unverified accounts and cooldowns have the same response.
     * Anonymous access is allowed, but missing/invalid CSRF is rejected with 403.
     * @param userid account name, normalized by the service
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "202", description = "Request accepted, including unknown/unverified accounts and active cooldowns", content = @Content)
    })
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a password recovery email",
        description = "Always returns 202, including unknown accounts and resend cooldowns. Sends only to a verified current email. Available during password lockout. Requires the CSRF cookie/header pair.")
    public void request(@PathVariable String userid) { recovery.requestPasswordRecovery(userid); }

    /**
     * Replaces credentials using a recovery code and returns HTTP 204 without establishing a session.
     * Anonymous access is allowed, but missing/invalid CSRF is rejected with 403.
     * @param userid account name, normalized by the service
     * @param request recovery code and raw replacement password
     * @throws com.firefighters.auth.AccountException mapped to 400 for an invalid password or unusable recovery attempt
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Password reset; log in with the new password", content = @Content),
        @ApiResponse(responseCode = "400", description = "Invalid replacement password or unusable recovery code; malformed JSON or a missing body uses the framework error representation",
            content = @Content(mediaType = "application/json", schema = @Schema(anyOf = {ApiError.class, Map.class})))
    })
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reset a password using a recovery code",
        description = "Accepts any unexpired password recovery code for this account and current verified email. Clears password lockout, invalidates all recovery codes, remembered logins and existing sessions. Log in with the new password afterward. Requires the CSRF cookie/header pair.")
    public void reset(@PathVariable String userid, @RequestBody ResetRequest request) { recovery.resetPassword(userid, request.token(), request.password()); }
}
