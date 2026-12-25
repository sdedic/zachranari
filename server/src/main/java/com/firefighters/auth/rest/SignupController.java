package com.firefighters.auth.rest;

import com.firefighters.auth.Registration;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.Usernames;
import io.swagger.v3.oas.annotations.Operation;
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
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user and queue the initial email confirmation",
        description = "Returns the user resource location. Log in to establish a restricted session before verification.")
    public ResponseEntity<Void> signup(@RequestBody Registration registration) {
        accounts.register(registration.username(), registration.password(), registration.email());
        return ResponseEntity.created(URI.create("/users/" + Usernames.normalize(registration.username()))).build();
    }
}
