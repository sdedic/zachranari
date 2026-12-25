package com.firefighters.auth;

import io.swagger.v3.oas.annotations.media.Schema;

public record Registration(String username, String password,
    @Schema(format = "email", requiredMode = Schema.RequiredMode.REQUIRED) String email) {}
