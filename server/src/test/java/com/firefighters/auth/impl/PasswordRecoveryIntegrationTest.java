package com.firefighters.auth.impl;

import com.firefighters.auth.AccountTokenFixtures;
import com.firefighters.auth.spring.*;
import com.firefighters.dao.auth.*;
import com.firefighters.dao.signup.RegistrationEmail;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.impl.mail.RegistrationEmailWorker;
import java.net.*;
import java.net.http.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.firefighters.auth.AccountException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "firefighters.auth.password-max-attempts=3", "firefighters.auth.password-lockout-duration=2m",
    "firefighters.password-recovery.max-attempts=2"
})
@ActiveProfiles("test")
class PasswordRecoveryIntegrationTest {
    private static final String OLD = "correct horse battery";
    private static final String NEW = "another correct password";
    @LocalServerPort int port;
    @Autowired AccountManagement management;
    @Autowired PasswordAuthenticationProvider authentication;
    @Autowired AccountRepository accounts;
    @Autowired AccountTokenRepository tokens;
    @Autowired RegistrationEmailRepository emails;
    @Autowired PersistentLoginRepository logins;
    @Autowired RegistrationEmailWorker delivery;
    @Autowired org.springframework.security.web.authentication.rememberme.PersistentTokenBasedRememberMeServices rememberedLogins;
    @Autowired PasswordEncoder passwords;
    @Autowired org.springframework.data.jdbc.core.JdbcAggregateOperations aggregates;
    @MockitoBean JavaMailSender mail;
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach void clearQueue() { emails.deleteAll(); }

    private String pending() {
        String username = "recovery_" + UUID.randomUUID().toString().substring(0, 8);
        management.register(username, OLD, username + "@example.test");
        return username;
    }

    private String verified() {
        String username = pending();
        management.confirmEmail(username, emails.findByUsername(username).getFirst().token());
        return username;
    }

    private void failPassword(String username) {
        assertThatThrownBy(() -> authentication.authenticate(new UsernamePasswordAuthenticationToken(username, "wrong password")))
            .isInstanceOf(AuthenticationException.class);
    }

    private RegistrationEmail recoveryEmail(String username) {
        return emails.findByUsername(username).stream().filter(email -> email.purpose() == TokenPurpose.PASSWORD_RESET)
            .reduce((first, second) -> second).orElseThrow();
    }

    private URI uri(String path) { return URI.create("http://localhost:" + port + path); }
    private CookieManager cookies() { return new CookieManager(null, CookiePolicy.ACCEPT_ALL); }
    private HttpClient client(CookieManager cookies) { return HttpClient.newBuilder().cookieHandler(cookies).build(); }
    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private HttpResponse<String> post(HttpClient client, CookieManager cookies, String path, String contentType, String body) throws Exception {
        var csrf = cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("XSRF-TOKEN") && !cookie.hasExpired())
            .findFirst().orElseThrow();
        return client.send(HttpRequest.newBuilder(uri(path)).header("X-XSRF-TOKEN", csrf.getValue())
            .header("Content-Type", contentType).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    private HttpResponse<String> postJson(HttpClient client, CookieManager cookies, String path, Object body) throws Exception {
        return post(client, cookies, path, "application/json", json.writeValueAsString(body));
    }

    @Test
    void lockoutCountsConsecutiveFailuresAndDoesNotExtendWhileLocked() {
        String username = verified();
        failPassword(username);
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isEqualTo(1);
        authentication.authenticate(new UsernamePasswordAuthenticationToken(username, OLD));
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isZero();
        for (int i = 0; i < 3; i++) failPassword(username);
        var locked = accounts.findById(username).orElseThrow();
        assertThat(locked.passwordAttempts()).isEqualTo(3);
        assertThat(locked.passwordLockoutUntil()).isBetween(Instant.now().plusSeconds(118), Instant.now().plusSeconds(121));
        assertThatThrownBy(() -> authentication.authenticate(new UsernamePasswordAuthenticationToken(username, OLD)))
            .isInstanceOf(AuthenticationException.class);
        failPassword(username);
        assertThat(accounts.findById(username).orElseThrow().passwordLockoutUntil()).isEqualTo(locked.passwordLockoutUntil());
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isEqualTo(3);

        accounts.save(new Account(locked.username(), locked.passwordHash(), locked.email(), locked.emailVerified(), locked.proposedEmail(),
            locked.passwordAttempts(), Instant.now().minusSeconds(1), locked.emailConfirmationAttempts(), locked.passwordRecoveryAttempts(),
            locked.credentialsVersion(), locked.createdAt(), locked.version()));
        failPassword(username);
        var restarted = accounts.findById(username).orElseThrow();
        assertThat(restarted.passwordAttempts()).isEqualTo(1);
        assertThat(restarted.passwordLockoutUntil()).isNull();
        authentication.authenticate(new UsernamePasswordAuthenticationToken(username, OLD));
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isZero();
    }

    @Test
    void loginErrorsReportRemainingAttemptsAndStableLockoutTime() throws Exception {
        String username = verified();
        var cookies = cookies();
        try (var client = client(cookies)) {
            get(client, "/auth/me");
            Instant lockedUntil = null;
            for (int remaining = 2; remaining >= 0; remaining--) {
                var result = post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                    "username=" + username + "&password=incorrect");
                assertThat(result.statusCode()).isEqualTo(401);
                assertThat(result.headers().firstValue("Content-Type").orElseThrow()).contains("application/json");
                assertThat(result.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
                var error = json.readTree(result.body());
                assertThat(error.path("message").asText()).isEqualTo("Invalid username or password");
                assertThat(error.path("remainingAttempts").asInt(-1)).isEqualTo(remaining);
                if (remaining > 0) {
                    assertThat(error.path("lockoutUntil").isNull()).isTrue();
                } else {
                    lockedUntil = Instant.parse(error.path("lockoutUntil").asText());
                    assertThat(lockedUntil).isCloseTo(accounts.findById(username).orElseThrow().passwordLockoutUntil(),
                        org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
                }
            }
            // Even the correct password remains blocked without changing the lockout deadline.
            var blocked = post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=correct+horse+battery");
            assertThat(blocked.statusCode()).isEqualTo(401);
            var error = json.readTree(blocked.body());
            assertThat(error.path("remainingAttempts").asInt(-1)).isZero();
            assertThat(Instant.parse(error.path("lockoutUntil").asText())).isCloseTo(lockedUntil,
                org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));

            var locked = accounts.findById(username).orElseThrow();
            accounts.save(new Account(locked.username(), locked.passwordHash(), locked.email(), locked.emailVerified(), locked.proposedEmail(),
                locked.passwordAttempts(), Instant.now().minusSeconds(1), locked.emailConfirmationAttempts(), locked.passwordRecoveryAttempts(),
                locked.credentialsVersion(), locked.createdAt(), locked.version()));
            var restarted = post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=incorrect");
            assertThat(restarted.statusCode()).isEqualTo(401);
            assertThat(json.readTree(restarted.body()).path("remainingAttempts").asInt(-1)).isEqualTo(2);
            assertThat(json.readTree(restarted.body()).path("lockoutUntil").isNull()).isTrue();
        }
    }

    @Test
    void unknownAccountsHaveTheSameErrorShapeWithoutInventedAttemptCounts() throws Exception {
        var cookies = cookies();
        try (var client = client(cookies)) {
            get(client, "/auth/me");
            var result = post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=missing_" + UUID.randomUUID().toString().substring(0, 8) + "&password=incorrect");
            assertThat(result.statusCode()).isEqualTo(401);
            var error = json.readTree(result.body());
            assertThat(error.size()).isEqualTo(3);
            assertThat(error.path("message").asText()).isEqualTo("Invalid username or password");
            assertThat(error.path("remainingAttempts").isNull()).isTrue();
            assertThat(error.path("lockoutUntil").isNull()).isTrue();
        }
    }

    @Test
    void oversizedPasswordIsAnIncorrectAttemptRatherThanAnAuthenticationError() {
        String username = verified();
        assertThatThrownBy(() -> authentication.authenticate(new UsernamePasswordAuthenticationToken(username, "a".repeat(73))))
            .isInstanceOf(AuthenticationException.class);
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isEqualTo(1);
    }

    @Test
    void concurrentPasswordFailuresCannotLoseUpdatesOrExceedLockedThreshold() throws Exception {
        String username = verified();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var jobs = new ArrayList<java.util.concurrent.Callable<Void>>();
            for (int i = 0; i < 6; i++) jobs.add(() -> { failPassword(username); return null; });
            for (var result : executor.invokeAll(jobs)) result.get();
        }
        var account = accounts.findById(username).orElseThrow();
        assertThat(account.passwordAttempts()).isEqualTo(3);
        assertThat(account.isLockedOut(Instant.now())).isTrue();
    }

    @Test
    void recoveryRequestIsGenericThrottledAndUsesVerifiedEmailDuringLockout() throws Exception {
        String username = verified();
        accounts.save(accounts.findById(username).orElseThrow().proposeEmail("proposed@example.test"));
        for (int i = 0; i < 3; i++) failPassword(username);
        var before = accounts.findById(username).orElseThrow();
        String pending = pending();
        var cookies = cookies();
        try (var client = client(cookies)) {
            get(client, "/auth/me");
            for (String name : List.of(username, username, pending, "missing_account")) {
                var result = postJson(client, cookies, "/users/" + name + "/password-recovery", Map.of());
                assertThat(result.statusCode()).isEqualTo(202);
                assertThat(result.body()).isEmpty();
            }
        }
        var job = recoveryEmail(username);
        assertThat(job.email()).isEqualTo(before.email()).isNotEqualTo(before.proposedEmail());
        assertThat(emails.findByUsername(username)).hasSize(1);
        assertThat(tokens.findByUsernameAndPurpose(pending, TokenPurpose.PASSWORD_RESET)).isEmpty();
        var after = accounts.findById(username).orElseThrow();
        assertThat(after.passwordAttempts()).isEqualTo(3);
        assertThat(after.passwordLockoutUntil()).isEqualTo(before.passwordLockoutUntil());
        assertThat(delivery.deliverPending()).isEqualTo(2); // pending registration and recovery
        var messages = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, times(2)).send(messages.capture());
        assertThat(messages.getAllValues()).anySatisfy(message -> {
            assertThat(message.getSubject()).isEqualTo("Reset your Firefighters password");
            assertThat(message.getText()).contains(job.token(), "password has not been changed");
            assertThat(message.getTo()).containsExactly(before.email());
        });
    }

    @Test
    void anyRecoveryCodeResetsPasswordClearsLockoutAndRevokesSessionsAndRememberedLogins() throws Exception {
        String username = verified();
        var browserCookies = cookies();
        var anonymousCookies = cookies();
        try (var browser = client(browserCookies); var anonymous = client(anonymousCookies)) {
            get(browser, "/auth/me");
            assertThat(post(browser, browserCookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=correct+horse+battery").statusCode()).isEqualTo(204);
            String remembered = browserCookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("FIREFIGHTERS_LOGIN")).findFirst().orElseThrow().getValue();
            assertThat(logins.countByUsername(username)).isEqualTo(1);
            for (int i = 0; i < 3; i++) failPassword(username);
            management.requestPasswordRecovery(username);
            var first = recoveryEmail(username);
            AccountTokenFixtures.allowResend(tokens, username, TokenPurpose.PASSWORD_RESET);
            management.requestPasswordRecovery(username);
            var second = emails.findByUsername(username).stream().filter(email -> !email.id().equals(first.id())).findFirst().orElseThrow();
            assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).hasSize(2);

            get(anonymous, "/auth/me");
            assertThat(postJson(anonymous, anonymousCookies, "/users/" + username + "/password-recovery/reset",
                Map.of("token", first.token().toLowerCase(java.util.Locale.ROOT), "password", NEW)).statusCode()).isEqualTo(204);
            var reset = accounts.findById(username).orElseThrow();
            assertThat(reset.passwordAttempts()).isZero();
            assertThat(reset.passwordLockoutUntil()).isNull();
            assertThat(reset.credentialsVersion()).isEqualTo(1);
            assertThat(passwords.matches(NEW, reset.passwordHash())).isTrue();
            assertThat(passwords.matches(OLD, reset.passwordHash())).isFalse();
            assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).isEmpty();
            assertThat(emails.findByUsername(username)).isEmpty();
            assertThat(logins.countByUsername(username)).isZero();
            assertThat(get(browser, "/api/protected").statusCode()).isEqualTo(401);
            assertThat(json.readTree(get(browser, "/auth/me").body()).path("state").asText()).isEqualTo("ANONYMOUS");
            try (var replay = HttpClient.newHttpClient()) {
                var result = replay.send(HttpRequest.newBuilder(uri("/auth/me"))
                    .header("Cookie", "FIREFIGHTERS_LOGIN=" + remembered).build(), HttpResponse.BodyHandlers.ofString());
                assertThat(json.readTree(result.body()).path("state").asText()).isEqualTo("ANONYMOUS");
            }
            assertThat(postJson(anonymous, anonymousCookies, "/users/" + username + "/password-recovery/reset",
                Map.of("token", second.token(), "password", OLD)).statusCode()).isEqualTo(400);
            assertThat(post(anonymous, anonymousCookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=another+correct+password").statusCode()).isEqualTo(204);
        }
    }

    @Test
    void stalePasswordAuthenticationCannotIssueARememberedLoginAfterReset() {
        String username = verified();
        var authenticatedBeforeReset = authentication.authenticate(new UsernamePasswordAuthenticationToken(username, OLD));
        management.requestPasswordRecovery(username);
        management.resetPassword(username, recoveryEmail(username).token(), NEW);
        rememberedLogins.loginSuccess(new org.springframework.mock.web.MockHttpServletRequest(),
            new org.springframework.mock.web.MockHttpServletResponse(), authenticatedBeforeReset);
        assertThat(logins.countByUsername(username)).isZero();
    }

    @Test
    void recoveryTokenAttemptLimitIsIndependentFromPasswordsAndResendRetainsEarlierValidCode() {
        String username = verified();
        failPassword(username);
        management.requestPasswordRecovery(username);
        var original = recoveryEmail(username);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> management.resetPassword(username, "0000000000", NEW)).isInstanceOf(AccountException.class);
        }
        var limited = accounts.findById(username).orElseThrow();
        assertThat(limited.passwordRecoveryAttempts()).isEqualTo(2);
        assertThat(limited.passwordAttempts()).isEqualTo(1);
        assertThat(limited.emailConfirmationAttempts()).isZero();
        assertThatThrownBy(() -> management.resetPassword(username, original.token(), NEW)).isInstanceOf(AccountException.class);
        AccountTokenFixtures.allowResend(tokens, username, TokenPurpose.PASSWORD_RESET);
        management.requestPasswordRecovery(username);
        assertThat(accounts.findById(username).orElseThrow().passwordRecoveryAttempts()).isZero();
        management.resetPassword(username, original.token(), NEW);
        assertThat(passwords.matches(NEW, accounts.findById(username).orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void expiredRecoveryCodeDoesNotBypassResendCooldownOrResetPassword() {
        String username = verified();
        management.requestPasswordRecovery(username);
        var original = recoveryEmail(username);
        AccountTokenFixtures.expireAt(tokens, original.tokenHash(), Instant.now().minusSeconds(1));
        management.requestPasswordRecovery(username);
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).hasSize(1);
        assertThatThrownBy(() -> management.resetPassword(username, original.token(), NEW)).isInstanceOf(AccountException.class);
        assertThat(passwords.matches(OLD, accounts.findById(username).orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void tokenPurposeAndDestinationAreCheckedAndEmailChangeRetainsOriginalAddress() {
        String username = verified();
        var account = accounts.findById(username).orElseThrow();
        String originalEmail = account.email();
        var proposed = accounts.save(account.proposeEmail("new_" + username + "@example.test"));
        assertThat(proposed.email()).isEqualTo(originalEmail);
        assertThat(proposed.proposedEmail()).isNotEqualTo(originalEmail);
        String code = "ABCD234567";
        var now = Instant.now();
        // Fixture for future email-change support. Test through the facade, not private token mechanics.
        aggregates.insert(new AccountToken(passwords.encode(code), username, TokenPurpose.EMAIL_VERIFICATION,
            proposed.proposedEmail(), now, now.plusSeconds(900), now.plusSeconds(60)));
        management.requestPasswordRecovery(username); // independent cooldown by purpose
        var reset = recoveryEmail(username);
        assertThat(reset.email()).isEqualTo(originalEmail);
        assertThatThrownBy(() -> management.resetPassword(username, code, NEW)).isInstanceOf(AccountException.class);
        // A recovery token issued for the old verified address cannot reset after an email change.
        accounts.save(accounts.findById(username).orElseThrow().confirmEmail());
        assertThatThrownBy(() -> management.resetPassword(username, reset.token(), NEW)).isInstanceOf(AccountException.class);
    }

    @Test
    void confirmationRejectsACodeForAnEarlierProposedAddress() {
        String username = pending();
        var original = emails.findByUsername(username).getFirst();
        var account = accounts.findById(username).orElseThrow();
        accounts.save(account.proposeEmail("other_" + username + "@example.test"));
        assertThatThrownBy(() -> management.confirmEmail(username, original.token()))
            .isInstanceOf(AccountException.class);
        assertThat(accounts.findById(username).orElseThrow().emailVerified()).isFalse();
    }

    @Test
    void recoveryEndpointsRequireCsrfAndPasswordPolicyIsPreserved() throws Exception {
        String username = verified();
        management.requestPasswordRecovery(username);
        var token = recoveryEmail(username);
        try (var client = HttpClient.newHttpClient()) {
            for (String path : List.of("/users/" + username + "/password-recovery", "/users/" + username + "/password-recovery/reset")) {
                var result = client.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
                assertThat(result.statusCode()).isEqualTo(403);
            }
        }
        for (String password : List.of("short", "a".repeat(73))) {
            assertThatThrownBy(() -> management.resetPassword(username, token.token(), password)).isInstanceOf(AccountException.class);
        }
        assertThat(tokens.existsById(token.tokenHash())).isTrue();
        management.resetPassword(username, token.token(), NEW);
    }
}
