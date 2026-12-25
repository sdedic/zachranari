package com.firefighters.auth.dao;

/**
 * Separates email-address verification from password recovery in {@link AccountToken} and {@link RegistrationEmail}.
 */
public enum TokenPurpose {
    EMAIL_VERIFICATION, PASSWORD_RESET
}
