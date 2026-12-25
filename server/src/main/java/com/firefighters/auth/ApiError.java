package com.firefighters.auth;

public record ApiError(String message, RegistrationStatus registration) {}
