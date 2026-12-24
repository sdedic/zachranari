package com.firefighters.auth;

/** Editable profile and email-change state; never contains password material. */
public record Profile(String username, String title, String email, String proposedEmail, boolean emailVerified,
        RegistrationStatus emailConfirmation) {}
