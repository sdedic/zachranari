package com.firefighters.auth.impl;

import java.util.Locale;

/** Canonical account-name representation shared by application and authentication adapters. */
public final class Usernames {
    private Usernames() {}

    public static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }
}
