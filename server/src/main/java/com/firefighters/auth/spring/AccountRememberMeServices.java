package com.firefighters.auth.spring;

import com.firefighters.auth.impl.RememberedLoginTransactions;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.InvalidCookieException;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

public class AccountRememberMeServices extends PersistentTokenBasedRememberMeServices {
    private static final Logger LOG = LoggerFactory.getLogger(AccountRememberMeServices.class);
    private final RememberedLoginTransactions rememberedLogins;

    public AccountRememberMeServices(String key, UserDetailsService accounts, PersistentTokenRepository tokens,
            RememberedLoginTransactions rememberedLogins) {
        super(key, accounts, tokens);
        this.rememberedLogins = rememberedLogins;
    }

    @Override
    protected UserDetails processAutoLoginCookie(String[] cookies, HttpServletRequest request, HttpServletResponse response) {
        if (cookies.length != 2) throw new InvalidCookieException("Invalid remembered login");
        var user = rememberedLogins.restore(cookies[0], () -> super.processAutoLoginCookie(cookies, request, response));
        LOG.info("Remembered authentication succeeded for user {}", user.getUsername());
        return user;
    }

    @Override
    protected void onLoginSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        // A password-only registration session must not receive a persistent login.
        if (authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_PLAYER"))) {
            if (!rememberedLogins.issue(authentication, () -> super.onLoginSuccess(request, response, authentication))) {
                cancelCookie(request, response);
            }
        } else {
            cancelCookie(request, response);
        }
    }
}
