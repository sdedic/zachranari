package com.firefighters.auth.impl;

import com.firefighters.auth.AccountTokenFixtures;
import com.firefighters.auth.AccountManagement;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.PersistentLoginRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.profile.AccountProfileRepository;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ProfileIntegrationTest {
    private static final String PASSWORD = "correct horse battery";
    private static final String NEW_PASSWORD = "another correct password";
    @LocalServerPort int port;
    @Autowired AccountManagement management;
    @Autowired AccountRepository accounts;
    @Autowired AccountProfileRepository profiles;
    @Autowired AccountTokenRepository tokens;
    @Autowired PersistentLoginRepository logins;
    @Autowired RegistrationEmailRepository emails;
    @Autowired PasswordEncoder passwords;
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach void clearQueue() { emails.deleteAll(); }

    private String register(boolean confirmed) {
        String username = "profile_" + UUID.randomUUID().toString().substring(0, 8);
        management.register(username, PASSWORD, username + "@example.test");
        if (confirmed) management.confirmEmail(username, code(username, TokenPurpose.EMAIL_VERIFICATION));
        return username;
    }

    private String code(String username, TokenPurpose purpose) {
        return emails.findByUsername(username).stream().filter(email -> email.purpose() == purpose)
            .reduce((first, second) -> second).orElseThrow().token();
    }

    private Browser browser() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var browser = new Browser(HttpClient.newBuilder().cookieHandler(cookies).build(), cookies, "http://localhost:" + port);
        browser.get("/auth/me");
        return browser;
    }

    private Browser login(String username) throws Exception {
        var browser = browser();
        assertThat(browser.login(username, PASSWORD).statusCode()).isEqualTo(204);
        return browser;
    }

    private Map<String, String> update(String title, String email) {
        return Map.of("title", title, "email", email, "currentPassword", "", "password", "", "passwordConfirmation", "");
    }

    private String email(String username) { return username + "@example.test"; }
    private String changedEmail(String username) { return username + "@new.example.test"; }

    @Test
    void createsEmptyProfilesAndOnlyEditsTheSignedInAccount() throws Exception {
        String username = register(true);
        String other = register(true);
        var browser = login(username);
        assertThat(profiles.findById(username).orElseThrow().title()).isEmpty();
        var initial = json.readTree(browser.get("/users/" + username).body());
        assertThat(initial.path("title").asText()).isEmpty();
        assertThat(initial.path("email").asText()).isEqualTo(email(username));
        assertThat(initial.has("passwordHash")).isFalse();
        assertThat(initial.path("links").path("self").asText()).isEqualTo("/users/" + username);
        assertThat(initial.path("links").has("emailChange")).isFalse();
        assertThat(browser.get("/users/" + username + "/email-change").statusCode()).isEqualTo(404);
        assertThat(browser.get("/users/" + other).statusCode()).isEqualTo(403);
        assertThat(browser.post("/users/" + other, update("Forbidden", email(other))).statusCode()).isEqualTo(403);
        assertThat(browser.post("/users/" + username, update("Captain", email(username))).statusCode()).isEqualTo(200);
        assertThat(profiles.findById(username).orElseThrow().title()).isEqualTo("Captain");
        assertThat(profiles.findById(other).orElseThrow().title()).isEmpty();
        assertThat(browser.post("/users/" + username, update("x".repeat(121), email(username))).statusCode()).isEqualTo(400);
        assertThat(browser.post("/users/" + username, update("", email(username))).statusCode()).isEqualTo(200);
        assertThat(profiles.findById(username).orElseThrow().title()).isEmpty();
    }

    @Test
    void requiresConfirmedSessionAndCsrfProtection() throws Exception {
        var anonymous = browser();
        assertThat(anonymous.get("/users/unknown").statusCode()).isEqualTo(401);
        assertThat(anonymous.post("/users/unknown", update("Captain", "x@example.test")).statusCode()).isEqualTo(401);
        String username = register(false);
        assertThat(profiles.findById(username)).isPresent();
        var pending = login(username);
        assertThat(pending.get("/users/" + username).statusCode()).isEqualTo(200);
        assertThat(pending.delete("/users/" + username + "/email-change").statusCode()).isEqualTo(403);
        String confirmed = register(true);
        var player = login(confirmed);
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/users/" + confirmed))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(update("Captain", email(confirmed))))).build();
        assertThat(player.client().send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
    }

    @Test
    void passwordChangeRequiresCurrentPasswordAndMatchingConfirmationAndRevokesOlderSessions() throws Exception {
        String username = register(true);
        var current = login(username);
        var older = login(username);
        var changes = Map.of("title", "Captain", "email", email(username), "currentPassword", "wrong password",
            "password", NEW_PASSWORD, "passwordConfirmation", NEW_PASSWORD);
        assertThat(current.post("/users/" + username, changes).statusCode()).isEqualTo(400);
        assertThat(accounts.findById(username).orElseThrow().passwordAttempts()).isEqualTo(1);
        assertThat(profiles.findById(username).orElseThrow().title()).isEmpty();
        assertThat(passwords.matches(PASSWORD, accounts.findById(username).orElseThrow().passwordHash())).isTrue();
        assertThat(current.post("/users/" + username, Map.of("title", "Captain", "email", email(username),
            "currentPassword", PASSWORD, "password", NEW_PASSWORD, "passwordConfirmation", "does not match")).statusCode()).isEqualTo(400);
        management.requestPasswordRecovery(username);
        assertThat(current.post("/users/" + username, Map.of("title", "Captain", "email", email(username),
            "currentPassword", PASSWORD, "password", NEW_PASSWORD, "passwordConfirmation", NEW_PASSWORD)).statusCode()).isEqualTo(200);
        assertThat(current.get("/users/" + username).statusCode()).isEqualTo(200);
        assertThat(older.get("/users/" + username).statusCode()).isEqualTo(401);
        assertThat(passwords.matches(NEW_PASSWORD, accounts.findById(username).orElseThrow().passwordHash())).isTrue();
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).isEmpty();
        assertThat(logins.findAll()).filteredOn(token -> token.username().equals(username)).hasSize(1);
        assertThat(browser().login(username, PASSWORD).statusCode()).isEqualTo(401);
        assertThat(browser().login(username, NEW_PASSWORD).statusCode()).isEqualTo(204);
        // The current browser received the new CSRF token as well as a fresh session.
        assertThat(current.post("/users/" + username, update("Commander", email(username))).statusCode()).isEqualTo(200);
    }

    @Test
    void emailChangeKeepsOldAddressUntilConfirmationAndRevokesOldRecoveryCodes() throws Exception {
        String username = register(true);
        var browser = login(username);
        var requested = browser.post("/users/" + username, update("Captain", changedEmail(username)));
        assertThat(requested.statusCode()).isEqualTo(200);
        JsonNode profile = json.readTree(requested.body());
        assertThat(profile.path("email").asText()).isEqualTo(email(username));
        assertThat(profile.path("proposedEmail").asText()).isEqualTo(changedEmail(username));
        assertThat(profile.path("emailConfirmation").path("email").asText()).isEqualTo(changedEmail(username));
        assertThat(accounts.findById(username).orElseThrow().emailVerified()).isTrue();
        String changeUrl = profile.path("links").path("emailChange").asText();
        assertThat(changeUrl).isEqualTo("/users/" + username + "/email-change");
        var change = browser.get(changeUrl);
        assertThat(change.statusCode()).isEqualTo(200);
        assertThat(json.readTree(change.body()).path("email").asText()).isEqualTo(changedEmail(username));
        var pending = browser.get(profile.path("links").path("confirmations").asText());
        assertThat(pending.statusCode()).isEqualTo(200);
        var entries = json.readTree(pending.body());
        assertThat(entries.size()).isEqualTo(1);
        assertThat(entries.get(0).path("email").asText()).isEqualTo(changedEmail(username));
        assertThat(entries.get(0).has("token")).isFalse();
        assertThat(entries.get(0).has("tokenHash")).isFalse();
        String code = code(username, TokenPurpose.EMAIL_VERIFICATION);
        management.requestPasswordRecovery(username);
        assertThat(emails.findByUsername(username)).anySatisfy(mail -> {
            assertThat(mail.purpose()).isEqualTo(TokenPurpose.PASSWORD_RESET);
            assertThat(mail.email()).isEqualTo(email(username));
        });
        var confirmed = browser.post("/auth/me/verify", Map.of("token", code));
        assertThat(confirmed.statusCode()).isEqualTo(303);
        assertThat(confirmed.headers().firstValue("Location")).contains("/web/profile");
        assertThat(json.readTree(browser.get("/users/" + username).body()).path("email").asText()).isEqualTo(changedEmail(username));
        assertThat(accounts.findById(username).orElseThrow().proposedEmail()).isNull();
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).isEmpty();
        assertThat(emails.findByUsername(username)).isEmpty();
        assertThat(browser.get(changeUrl).statusCode()).isEqualTo(404);
        var updated = json.readTree(browser.get("/users/" + username).body());
        assertThat(updated.path("links").has("emailChange")).isFalse();
        assertThat(json.readTree(browser.get("/users/" + username + "/confirmations").body()).isEmpty()).isTrue();
        assertThat(browser.post("/auth/me/verify", Map.of("token", code)).statusCode()).isEqualTo(409);
    }

    @Test
    void resendRespectsCooldownAndCancellationDiscardsEveryConfirmationCode() throws Exception {
        String username = register(true);
        var browser = login(username);
        assertThat(browser.post("/users/" + username, update("", changedEmail(username))).statusCode()).isEqualTo(200);
        String firstCode = code(username, TokenPurpose.EMAIL_VERIFICATION);
        assertThat(browser.post("/users/" + username + "/confirmations", Map.of()).statusCode()).isEqualTo(429);
        AccountTokenFixtures.allowResend(tokens, username, TokenPurpose.EMAIL_VERIFICATION);
        assertThat(browser.post("/users/" + username + "/confirmations", Map.of()).statusCode()).isEqualTo(201);
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).hasSize(2);
        var pending = json.readTree(browser.get("/users/" + username + "/confirmations").body());
        assertThat(pending.size()).isEqualTo(2);
        assertThat(pending.toString()).doesNotContain(firstCode, "tokenHash", "password");
        management.requestPasswordRecovery(username);
        assertThat(browser.delete("/users/" + username + "/email-change").statusCode()).isEqualTo(204);
        assertThat(browser.delete("/users/" + username + "/email-change").statusCode()).isEqualTo(204);
        assertThat(browser.get("/users/" + username + "/email-change").statusCode()).isEqualTo(404);
        assertThat(json.readTree(browser.get("/users/" + username + "/confirmations").body()).isEmpty()).isTrue();
        assertThat(accounts.findById(username).orElseThrow().email()).isEqualTo(email(username));
        assertThat(accounts.findById(username).orElseThrow().proposedEmail()).isNull();
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        assertThat(tokens.findByUsernameAndPurpose(username, TokenPurpose.PASSWORD_RESET)).hasSize(1);
        assertThat(emails.findByUsername(username)).noneMatch(mail -> mail.purpose() == TokenPurpose.EMAIL_VERIFICATION);
        assertThat(browser.post("/auth/me/verify", Map.of("token", firstCode)).statusCode()).isEqualTo(409);
        assertThat(browser.post("/users/" + username + "/confirmations", Map.of()).statusCode()).isEqualTo(409);
    }

    @Test
    void rejectsExpiredCodesAndCodesFromPreviousProposalsOrOtherAccounts() throws Exception {
        String username = register(true);
        String other = register(true);
        var browser = login(username);
        assertThat(browser.post("/users/" + username, update("", changedEmail(username))).statusCode()).isEqualTo(200);
        String firstCode = code(username, TokenPurpose.EMAIL_VERIFICATION);
        assertThat(browser.post("/users/" + username, update("", username + "@third.example.test")).statusCode()).isEqualTo(429);
        AccountTokenFixtures.allowResend(tokens, username, TokenPurpose.EMAIL_VERIFICATION);
        assertThat(browser.post("/users/" + username, update("", username + "@third.example.test")).statusCode()).isEqualTo(200);
        assertThat(browser.post("/auth/me/verify", Map.of("token", firstCode)).statusCode()).isEqualTo(400);
        String currentCode = code(username, TokenPurpose.EMAIL_VERIFICATION);
        var otherBrowser = login(other);
        assertThat(otherBrowser.post("/users/" + other, update("", changedEmail(other))).statusCode()).isEqualTo(200);
        assertThat(otherBrowser.post("/auth/me/verify", Map.of("token", currentCode)).statusCode()).isEqualTo(400);
        assertThat(accounts.findById(other).orElseThrow().emailConfirmationAttempts()).isEqualTo(1);
        for (var token : tokens.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)) {
            AccountTokenFixtures.expireAt(tokens, token.tokenHash(), Instant.now().minusSeconds(1));
        }
        assertThat(json.readTree(browser.get("/users/" + username + "/confirmations").body()).isEmpty()).isTrue();
        assertThat(browser.get("/users/" + username + "/email-change").statusCode()).isEqualTo(200);
        assertThat(browser.post("/auth/me/verify", Map.of("token", currentCode)).statusCode()).isEqualTo(400);
        assertThat(accounts.findById(username).orElseThrow().email()).isEqualTo(email(username));
    }

    @Test
    void emailMustBeAvailableBothWhenProposedAndWhenConfirmed() throws Exception {
        String username = register(true);
        String other = register(true);
        var first = login(username);
        var second = login(other);
        assertThat(first.post("/users/" + username, update("", email(other))).statusCode()).isEqualTo(409);
        String shared = username + "@shared.example.test";
        assertThat(first.post("/users/" + username, update("", shared)).statusCode()).isEqualTo(200);
        assertThat(second.post("/users/" + other, update("", shared)).statusCode()).isEqualTo(200);
        assertThat(first.post("/auth/me/verify", Map.of("token", code(username, TokenPurpose.EMAIL_VERIFICATION))).statusCode()).isEqualTo(303);
        assertThat(second.post("/auth/me/verify", Map.of("token", code(other, TokenPurpose.EMAIL_VERIFICATION))).statusCode()).isEqualTo(409);
        assertThat(accounts.findById(other).orElseThrow().email()).isEqualTo(email(other));
    }

    private record Browser(HttpClient client, CookieManager cookies, String origin) {
        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(URI.create(origin() + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, Object body) throws Exception {
            return post(path, "application/json", JsonMapper.builder().build().writeValueAsString(body));
        }

        HttpResponse<String> delete(String path) throws Exception {
            String csrf = cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .findFirst().orElseThrow().getValue();
            return client.send(HttpRequest.newBuilder(URI.create(origin() + path)).header("X-XSRF-TOKEN", csrf)
                .DELETE().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> login(String username, String password) throws Exception {
            return post("/auth/login", "application/x-www-form-urlencoded",
                "username=" + java.net.URLEncoder.encode(username, java.nio.charset.StandardCharsets.UTF_8)
                + "&password=" + java.net.URLEncoder.encode(password, java.nio.charset.StandardCharsets.UTF_8));
        }

        private HttpResponse<String> post(String path, String contentType, String body) throws Exception {
            String csrf = cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .findFirst().orElseThrow().getValue();
            return client.send(HttpRequest.newBuilder(URI.create(origin() + path)).header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", contentType).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
