package com.firefighters.auth;

/**
 * Account-operation error body returned by the auth REST exception advice.
 *
 * @param message failure description without credentials
 * @param registration confirmation/cooldown metadata when supplied by the failure, otherwise null
 */
public record ApiError(String message, RegistrationStatus registration) {}
