package com.firefighters.auth.impl;

import com.firefighters.auth.spring.AccountRememberMeServices;
import com.firefighters.auth.spring.CredentialVersionFilter;
import com.firefighters.auth.spring.LoginFailureHandler;
import com.firefighters.auth.spring.PasswordAuthenticationProvider;
import com.firefighters.auth.dao.AccountRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.RememberMeAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * Wires password/session/remembered authentication, cookie CSRF protection, and route authorization.
 * Pending accounts have restricted access; private media and game APIs currently require a confirmed player.
 *
 * @see com.firefighters.auth.SessionAuthentication
 */
@Configuration
public class SecurityConfiguration {
    @Value("${firefighters.auth.csrf-enabled:true}") boolean csrfEnabled;
    @Value("${firefighters.auth.remember-me-seconds}") int lifetime;
    @Value("${firefighters.auth.secure-cookies}") boolean secureCookies;

    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(PasswordAuthenticationProvider provider, PersistentTokenBasedRememberMeServices rememberMe) {
        return new ProviderManager(List.of(provider, new RememberMeAuthenticationProvider(rememberMe.getKey())));
    }

    @Bean
    PersistentTokenBasedRememberMeServices rememberMe(org.springframework.security.core.userdetails.UserDetailsService accounts, PersistentTokenRepository tokens,
            RememberedLoginTransactions rememberedLogins) {
        if (lifetime <= 0) throw new IllegalArgumentException("Login lifetime must be positive");
        var rememberMe = new AccountRememberMeServices(UUID.randomUUID().toString(), accounts, tokens, rememberedLogins);
        rememberMe.setAlwaysRemember(true);
        rememberMe.setTokenValiditySeconds(lifetime);
        rememberMe.setCookieName("FIREFIGHTERS_LOGIN");
        rememberMe.setUseSecureCookie(secureCookies);
        rememberMe.setCookieCustomizer(cookie -> cookie.setAttribute("SameSite", "Lax"));
        return rememberMe;
    }

    @Bean
    CookieCsrfTokenRepository csrfTokens() {
        var tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookiePath("/");
        tokens.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));
        return tokens;
    }

    @Bean
    SecurityContextRepository securityContexts() {
        return new DelegatingSecurityContextRepository(
            new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, PersistentTokenBasedRememberMeServices rememberMe,
            CookieCsrfTokenRepository csrfTokens, SecurityContextRepository contexts,
            AuthenticationManager authenticationManager, AccountRepository accountRepository,
            LoginFailureHandler loginFailures) throws Exception {
        return http
            .authenticationManager(authenticationManager)
            .addFilterAfter(new CredentialVersionFilter(accountRepository), AnonymousAuthenticationFilter.class)
            .securityContext(context -> context.securityContextRepository(contexts))
            .csrf(csrf -> {
                if (csrfEnabled) {
                    csrf.spa().csrfTokenRepository(csrfTokens);
                } else {
                    csrf.disable();
                }
            })
            .authorizeHttpRequests(auth -> auth
                // Check the private subtree before allowing public web resources.
                .requestMatchers("/web/private", "/web/private/**").hasRole("PLAYER")
                .requestMatchers(HttpMethod.GET, "/web/resources/**").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/web/resources/**").permitAll()
                .requestMatchers("/auth/me/verify").authenticated()
                .requestMatchers("/auth/**", "/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/users/*/password-recovery", "/users/*/password-recovery/reset").permitAll()
                .requestMatchers("/users/*/confirmations").authenticated()
                .requestMatchers(HttpMethod.GET, "/users/*").authenticated()
                .requestMatchers("/users/**").hasRole("PLAYER")
                .requestMatchers("/games", "/games/**", "/api/**").hasRole("PLAYER")
                .requestMatchers("/", "/index.html", "/favicon.ico", "/error",
                    "/actuator/health", "/actuator/health/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                .anyRequest().denyAll())
            .formLogin(form -> form.loginProcessingUrl("/auth/login")
                .successHandler((request, response, authentication) -> response.setStatus(204))
                .failureHandler(loginFailures))
            .rememberMe(remember -> remember.key(rememberMe.getKey()).rememberMeServices(rememberMe))
            .logout(logout -> logout.logoutUrl("/auth/logout")
                .deleteCookies("JSESSIONID", "FIREFIGHTERS_LOGIN")
                .logoutSuccessHandler((request, response, authentication) -> {
                    csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
                    response.setStatus(204);
                }))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> response.sendError(401, "Sign in required")))
            .requestCache(cache -> cache.disable())
            .build();
    }
}
