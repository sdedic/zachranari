package com.firefighters.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Establishes an HTTP session after an account operation has already authorized the identity.
 * Used after initial email verification and a profile password change; this is not a password-verification API.
 *
 * @see AccountManagement
 */
public interface SessionAuthentication {
    /**
     * Loads the account's current authorities, rotates an existing session ID, and saves the authenticated context.
     * Refreshes the CSRF cookie and invokes remembered-login handling, which currently issues cookies only for confirmed players.
     * The caller must already have authorized session establishment; this method does not check a password or code.
     * @param username account identity to establish
     * @param request request whose session is established/refreshed
     * @param response receives CSRF and applicable remembered-login cookies
     * @throws org.springframework.security.core.userdetails.UsernameNotFoundException if the account no longer exists
     */
    void establish(String username, HttpServletRequest request, HttpServletResponse response);
}
