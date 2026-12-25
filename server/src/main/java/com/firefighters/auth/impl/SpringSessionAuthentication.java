package com.firefighters.auth.impl;

import com.firefighters.auth.SessionAuthentication;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.stereotype.Component;

/**
 * HTTP implementation of {@link SessionAuthentication} that rotates session/CSRF state and invokes remembered login.
 */
@Component
class SpringSessionAuthentication implements SessionAuthentication {
    private static final Logger LOG = LoggerFactory.getLogger(SpringSessionAuthentication.class);
    private final UserDetailsService accounts;
    private final PersistentTokenBasedRememberMeServices rememberMe;
    private final SecurityContextRepository contexts;
    private final CookieCsrfTokenRepository csrf;

    SpringSessionAuthentication(UserDetailsService accounts, PersistentTokenBasedRememberMeServices rememberMe,
            SecurityContextRepository contexts, CookieCsrfTokenRepository csrf) {
        this.accounts = accounts;
        this.rememberMe = rememberMe;
        this.contexts = contexts;
        this.csrf = csrf;
    }

    @Override
    public void establish(String username, HttpServletRequest request, HttpServletResponse response) {
        var user = accounts.loadUserByUsername(username);
        var verified = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        if (request.getSession(false) != null) request.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(verified);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        csrf.saveToken(csrf.generateToken(request), request, response);
        rememberMe.loginSuccess(request, response, verified);
        LOG.info("Authenticated session established for user {}", user.getUsername());
    }
}
