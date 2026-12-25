package com.firefighters.auth.rest;

import io.swagger.v3.oas.annotations.headers.Header;
import java.util.Map;
import com.firefighters.auth.ApiError;
import com.firefighters.auth.Registration;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.Usernames;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Creates account resources through {@link AccountManagement}; signup does not establish a session.
 */
@RestController
@RequestMapping("/auth/signup")
public class SignupController {
    private final AccountManagement accounts;

    public SignupController(AccountManagement accounts) { this.accounts = accounts; }

    /**
     * Creates a pending account and returns HTTP 201 with its /users/{username} Location.
     * No session is established. The security chain rejects missing/invalid CSRF with 403.
     * @param registration username, raw password, and email
     * @return created-resource response with no body
     * @throws com.firefighters.auth.AccountException mapped to 400 for invalid input or 409 for an occupied name/address
     */
    @ForbiddenResponse
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Pending account created; log in before verification",
            headers = @Header(name = "Location", description = "Created user resource",
                schema = @Schema(type = "string")), content = @Content),
        @ApiResponse(responseCode = "400", description = "Invalid username, password, or email; malformed JSON or a missing body uses the framework error representation",
            content = @Content(mediaType = "application/json", schema = @Schema(anyOf = {ApiError.class, Map.class}))),
        @ApiResponse(responseCode = "409", description = "Username or email is already in use",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user and queue the initial email confirmation",
        description = "Returns the user resource location. Log in to establish a restricted session before verification.")
    public ResponseEntity<Void> signup(@RequestBody Registration registration) {
        accounts.register(registration.username(), registration.password(), registration.email());
        return ResponseEntity.created(URI.create("/users/" + Usernames.normalize(registration.username()))).build();
    }
}
