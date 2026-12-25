package com.firefighters.auth;

/**
 * Password-reset input for {@link AccountManagement#resetPassword(String, String, String)}.
 *
 * @param token raw recovery code scoped to the account and its current verified email
 * @param password raw new password subject to the registration password policy
 */
public record ResetRequest(String token, String password) {}
