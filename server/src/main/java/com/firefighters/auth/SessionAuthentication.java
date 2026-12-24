package com.firefighters.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** HTTP session establishment, kept separate from account-management operations. */
public interface SessionAuthentication {
    void establish(String username, HttpServletRequest request, HttpServletResponse response);
}
