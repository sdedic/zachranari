package com.firefighters.auth.rest;

import com.firefighters.auth.ApiError;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.RegistrationStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lists and issues confirmation resources through {@link AccountManagement}.
 * Requires a session; owner/admin authorization is currently deferred rather than enforced by this controller.
 */
@RestController
@AuthenticationRequired
@RequestMapping("/users/{userid}/confirmations")
public class ConfirmationController {
    private final AccountManagement accounts;

    public ConfirmationController(AccountManagement accounts) { this.accounts = accounts; }

    /**
     * Returns HTTP 200 confirmation metadata with no-store caching, newest first.
     * Requires a session (401 otherwise); this controller currently does not compare the requested user with the principal.
     * @param userid account whose pending-address confirmations are listed
     * @param response receives the cache-control header
     * @return active metadata without raw codes/hashes
     * @throws com.firefighters.auth.AccountException mapped to 404 for an unknown account
     */
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Active confirmation metadata, newest first", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", ref = "#/components/responses/AccountNotFound")
    })
    @GetMapping
    @Operation(summary = "List unexpired confirmations for the user's pending email, newest first",
        description = "Returns metadata only. Fine-grained owner/admin authorization is deferred; a session is currently required.")
    public List<RegistrationStatus> list(@PathVariable String userid, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return accounts.confirmations(userid);
    }

    /**
     * Queues another pending-address code and returns HTTP 201; earlier valid codes remain usable.
     * Requires a session and CSRF header (401/403 on rejection); owner authorization is currently deferred.
     * @param userid account for which to issue a code
     * @return new confirmation metadata
     * @throws com.firefighters.auth.AccountException mapped to 404 for an unknown account, 409 with no pending address,
     *     or 429 during cooldown; the latter includes Retry-After when metadata is present
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Confirmation queued; earlier unexpired codes remain valid", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", ref = "#/components/responses/AccountNotFound"),
        @ApiResponse(responseCode = "409", description = "No email confirmation is pending",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "429", ref = "#/components/responses/ConfirmationCooldown")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue an additional email confirmation and queue delivery",
        description = "Earlier unexpired codes remain valid. Cooldown violations return 429 with Retry-After.")
    public RegistrationStatus create(@PathVariable String userid) {
        return accounts.requestConfirmation(userid);
    }
}
