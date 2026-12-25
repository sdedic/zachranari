package com.firefighters.auth;

/**
 * Email-verification request passed to {@link AccountManagement#verifyEmail(String, String)}.
 *
 * @param token raw code; the service strips surrounding whitespace and compares case-insensitively
 */
public record Confirmation(String token) {}
