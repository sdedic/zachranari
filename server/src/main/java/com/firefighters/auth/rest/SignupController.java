package com.firefighters.auth.rest;

import com.firefighters.auth.Registration;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.Usernames;
import io.swagger.v3.oas.annotations.Operation;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth/signup")
public class SignupController {
    private final AccountManagement accounts;

    public SignupController(AccountManagement accounts) { this.accounts = accounts; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user and queue the initial email confirmation",
        description = "Returns the user resource location. Log in to establish a restricted session before verification.")
    public ResponseEntity<Void> signup(@RequestBody Registration registration) {
        accounts.register(registration.username(), registration.password(), registration.email());
        return ResponseEntity.created(URI.create("/users/" + Usernames.normalize(registration.username()))).build();
    }
}
