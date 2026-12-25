package com.firefighters.auth.impl;

import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.RegistrationStatus;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/users/{userid}/confirmations")
public class ConfirmationController {
    private final AccountManagement accounts;

    public ConfirmationController(AccountManagement accounts) { this.accounts = accounts; }

    @GetMapping
    @Operation(summary = "List unexpired confirmations for the user's pending email, newest first",
        description = "Returns metadata only. Fine-grained owner/admin authorization is deferred; a session is currently required.")
    public List<RegistrationStatus> list(@PathVariable String userid, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return accounts.confirmations(userid);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue an additional email confirmation and queue delivery",
        description = "Earlier unexpired codes remain valid. Cooldown violations return 429 with Retry-After.")
    public RegistrationStatus create(@PathVariable String userid) {
        return accounts.requestConfirmation(userid);
    }
}
