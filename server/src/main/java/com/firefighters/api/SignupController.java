package com.firefighters.api;

import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.RegistrationStatus;
import com.firefighters.auth.impl.Usernames;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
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

    public record Registration(String username, String password,
        @Schema(format = "email", requiredMode = Schema.RequiredMode.REQUIRED) String email) {}
    public record Confirmation(String token) {}
    public record ApiError(String message, RegistrationStatus registration) {}
}
