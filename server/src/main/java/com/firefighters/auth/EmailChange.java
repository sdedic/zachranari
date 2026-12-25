package com.firefighters.auth;

/**
 * Pending-email-change resource returned by GET /users/{userid}/email-change.
 *
 * @param email proposed replacement address
 * @param confirmation latest confirmation metadata, or null if no token remains
 */
public record EmailChange(String email, RegistrationStatus confirmation) {}
