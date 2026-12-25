package com.firefighters.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Signup input for {@link AccountManagement#register(String, String, String)}; contains a raw password.
 *
 * @param username account name, normalized to lowercase and validated as 3-40 ASCII letters, digits, or underscores
 * @param password raw password, at least 12 characters and at most 72 UTF-8 bytes
 * @param email valid address normalized by the service; ownership remains unverified until code confirmation
 */
public record Registration(String username, String password,
    @Schema(format = "email", requiredMode = Schema.RequiredMode.REQUIRED) String email) {}
