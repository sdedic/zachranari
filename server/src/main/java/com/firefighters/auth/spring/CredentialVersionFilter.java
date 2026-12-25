package com.firefighters.auth.spring;

import com.firefighters.auth.dao.AccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Invalidates sessions whose account was deleted or whose credential generation changed.
 * Used by the security chain so password-reset revocation works across server instances.
 */
// A database generation makes password-reset session revocation work across server instances.
public class CredentialVersionFilter extends OncePerRequestFilter {
    private final AccountRepository accounts;

    public CredentialVersionFilter(AccountRepository accounts) { this.accounts = accounts; }

    /**
     * {@inheritDoc}
     * Clears authentication and invalidates the HTTP session before continuing when the account/generation no longer matches.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            var account = accounts.findById(principal.getUsername()).orElse(null);
            if (account == null || account.credentialsVersion() != principal.credentialsVersion()) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
            }
        }
        chain.doFilter(request, response);
    }
}
