package com.firefighters.auth;

/**
 * Profile-edit request consumed by {@link AccountManagement#updateProfile(String, ProfileUpdate)}.
 * The title/email are required by the service; supplying any nonempty password field requests a password change.
 * The diagnostic string is redacted.
 *
 * @param title replacement title, non-null and at most 120 characters; empty clears it
 * @param email required valid address, stripped and lowercased before comparison; a changed address awaits confirmation
 * @param currentPassword raw current password required for a password change; otherwise null/empty
 * @param password raw new password, at least 12 characters and at most 72 UTF-8 bytes when changing it
 * @param passwordConfirmation must equal the new password when changing it
 */
public record ProfileUpdate(String title, String email, String currentPassword, String password,
        String passwordConfirmation) {
    /**
     * Reports whether any password-change field is non-null and nonempty; whitespace also counts as supplied.
     * @return true even for incomplete changes, which {@link AccountManagement#updateProfile(String, ProfileUpdate)} then validates
     */
    public boolean changesPassword() {
        return hasValue(currentPassword) || hasValue(password) || hasValue(passwordConfirmation);
    }

    private static boolean hasValue(String value) { return value != null && !value.isEmpty(); }

    @Override public String toString() { return "ProfileUpdate[redacted]"; }
}
