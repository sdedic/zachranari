package com.firefighters.auth;

import java.util.Locale;

/**
 * Canonical account-name normalization shared by {@link AccountManagement} and authentication adapters.
 * Normalization does not itself validate the registration username policy.
 */
public final class Usernames {
    private Usernames() {}

    /**
     * Strips surrounding whitespace and lowercases with the root locale; does not validate name syntax.
     * @param username supplied account name, possibly null
     * @return canonical form, or the empty string for null
     */
    public static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }
}
