package com.firefighters.auth;

public record ProfileUpdate(String title, String email, String currentPassword, String password,
        String passwordConfirmation) {
    public boolean changesPassword() {
        return hasValue(currentPassword) || hasValue(password) || hasValue(passwordConfirmation);
    }

    private static boolean hasValue(String value) { return value != null && !value.isEmpty(); }

    @Override public String toString() { return "ProfileUpdate[redacted]"; }
}
