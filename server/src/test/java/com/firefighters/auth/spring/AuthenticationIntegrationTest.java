package com.firefighters.auth.spring;

import com.firefighters.auth.AccountTokenFixtures;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import com.firefighters.auth.impl.mail.RegistrationEmailWorker;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import java.util.Map;
import java.util.regex.Pattern;
import static org.mockito.Mockito.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.auth.PersistentLoginRepository;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(AuthenticationIntegrationTest.GameApiProbe.class)
class AuthenticationIntegrationTest {
    @org.springframework.web.bind.annotation.RestController
    static class GameApiProbe {
        @org.springframework.web.bind.annotation.GetMapping("/api/test/game")
        public Map<String, String> game() { return Map.of("status", "ready"); }
    }

    @LocalServerPort int port;
    @Autowired AccountRepository accounts;
    @Autowired AccountTokenRepository codes;
    @Autowired PersistentLoginRepository tokens;
    @MockitoBean JavaMailSender mail;
    @Autowired RegistrationEmailWorker delivery;
    @Autowired RegistrationEmailRepository emails;

    @AfterEach
    void clearQueuedEmails() { emails.deleteAll(); }
    private final JsonMapper json = JsonMapper.builder().build();

    private URI uri(String path) { return URI.create("http://localhost:" + port + path); }

    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpCookie csrfCookie(CookieManager cookies) {
        return cookies.getCookieStore().getCookies().stream()
            .filter(cookie -> cookie.getName().equals("XSRF-TOKEN") && !cookie.hasExpired())
            .findFirst().orElseThrow();
    }

    private HttpResponse<String> post(HttpClient client, CookieManager cookies, String path, String contentType, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path))
            .header("X-XSRF-TOKEN", csrfCookie(cookies).getValue())
            .header("Content-Type", contentType).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString());
    }

    private void allowResend(String username) {
        AccountTokenFixtures.allowResend(codes, username, TokenPurpose.EMAIL_VERIFICATION);
    }

    private void expireAt(String username, Instant expiry) {
        for (var code : codes.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)) {
            AccountTokenFixtures.expireAt(codes, code.tokenHash(), expiry);
        }
    }

    private CookieManager cookies() { return new CookieManager(null, CookiePolicy.ACCEPT_ALL); }

    private String signup(HttpClient client, CookieManager cookies) throws Exception {
        assertThat(get(client, "/auth/me").statusCode()).isEqualTo(200);
        String username = "player_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        var created = post(client, cookies, "/auth/signup", "application/json",
            "{\"username\":\"" + username + "\",\"password\":\"correct horse battery\",\"email\":\"" + username + "@example.test\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.headers().firstValue("Location")).contains("/users/" + username);
        delivery.deliverPending();
        return username;
    }

    private String latestCode(String username) {
        delivery.deliverPending();
        var messages = mockingDetails(mail).getInvocations().stream()
            .filter(call -> call.getArguments().length == 1 && call.getArgument(0) instanceof SimpleMailMessage)
            .map(call -> (SimpleMailMessage) call.getArgument(0))
            .filter(message -> message.getTo()[0].equals(username + "@example.test")).toList();
        var match = Pattern.compile("(?m)^([A-Z2-9]{10})$").matcher(messages.getLast().getText());
        assertThat(match.find()).isTrue();
        return match.group(1);
    }

    private void pendingLogin(HttpClient client, CookieManager cookies, String username) throws Exception {
        assertThat(post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
            "username=" + username + "&password=correct+horse+battery").statusCode()).isEqualTo(204);
    }

    private String register(HttpClient client, CookieManager cookies) throws Exception {
        String username = signup(client, cookies);
        pendingLogin(client, cookies, username);
        assertThat(post(client, cookies, "/auth/me/verify", "application/json",
            json.writeValueAsString(Map.of("token", latestCode(username)))).statusCode()).isEqualTo(303);
        return username;
    }

    private HttpCookie login(HttpClient client, CookieManager cookies, String username) throws Exception {
        assertThat(post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
            "username=" + username.toUpperCase(java.util.Locale.ROOT) + "&password=correct+horse+battery").statusCode()).isEqualTo(204);
        return cookies.getCookieStore().getCookies().stream()
            .filter(cookie -> cookie.getName().equals("FIREFIGHTERS_LOGIN")).findFirst().orElseThrow();
    }

    @Test
    void publicPagesAndTeaserWorkButGameApisRequireAuthenticationAndFormsRequireCsrf() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            assertThat(json.readTree(get(client, "/auth/me").body()).path("state").asText()).isEqualTo("ANONYMOUS");
            assertThat(get(client, "/public/games/preview").statusCode()).isEqualTo(200);
            assertThat(get(client, "/public/info").statusCode()).isEqualTo(200);
            assertThat(get(client, "/users/unknown/confirmations").statusCode()).isEqualTo(401);
            assertThat(get(client, "/api/auth/me").statusCode()).isEqualTo(401);
            assertThat(get(client, "/api/test/game").statusCode()).isEqualTo(401);
            for (String endpoint : new String[]{"/auth/signup", "/auth/login", "/auth/logout", "/auth/me/verify", "/users/unknown/confirmations"}) {
                var response = client.send(HttpRequest.newBuilder(uri(endpoint))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(403);
            }
        }
    }

    @Test
    void restoresPersistentLoginAfterBrowserSessionEndsAndRevokesItOnLogout() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String username = register(client, cookies);
            assertThat(accounts.findById(username).orElseThrow().passwordHash())
                .startsWith("$2a$").doesNotContain("correct horse");
            var persistent = login(client, cookies, username);
            assertThat(persistent.isHttpOnly()).isTrue();
            assertThat(persistent.getMaxAge()).isBetween(2591940L, 2592000L);
            assertThat(json.readTree(get(client, "/auth/me").body()).path("username").asText()).isEqualTo(username);

            // A new browser process has no JSESSIONID, but retains persistent cookies.
            var restoredCookies = cookies();
            restoredCookies.getCookieStore().add(uri("/"), persistent);
            try (var restored = HttpClient.newBuilder().cookieHandler(restoredCookies).build()) {
                assertThat(json.readTree(get(restored, "/auth/me").body()).path("state").asText()).isEqualTo("AUTHENTICATED");
                var rotated = restoredCookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals("FIREFIGHTERS_LOGIN")).findFirst().orElseThrow();
                String savedToken = rotated.getValue();
                assertThat(post(restored, restoredCookies, "/auth/logout", "application/json", "{}").statusCode()).isEqualTo(204);
                assertThat(json.readTree(get(restored, "/auth/me").body()).path("state").asText()).isEqualTo("ANONYMOUS");
                assertThat(tokens.countByUsername(username)).isZero();
                try (var replay = HttpClient.newHttpClient()) {
                    var response = replay.send(HttpRequest.newBuilder(uri("/auth/me"))
                        .header("Cookie", "FIREFIGHTERS_LOGIN=" + savedToken).build(), HttpResponse.BodyHandlers.ofString());
                    assertThat(json.readTree(response.body()).path("state").asText()).isEqualTo("ANONYMOUS");
                }
            }
        }
    }

    @Test
    void rejectsExpiredTokensInvalidCredentialsAndDuplicateAccounts() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String username = register(client, cookies);
            assertThat(post(client, cookies, "/auth/signup", "application/json",
                "{\"username\":\"" + username.toUpperCase(java.util.Locale.ROOT) + "\",\"password\":\"another long password\",\"email\":\"duplicate@example.test\"}").statusCode()).isEqualTo(409);
            assertThat(post(client, cookies, "/auth/signup", "application/json",
                "{\"username\":\"new_player\",\"password\":\"short\",\"email\":\"short@example.test\"}").statusCode()).isEqualTo(400);
            assertThat(post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=incorrect").statusCode()).isEqualTo(401);
            var persistent = login(client, cookies, username);
            tokens.findByUsername(username).forEach(token ->
                tokens.save(token.rotate(token.token(), Instant.now().minusSeconds(2592001))));
            var restartedCookies = cookies();
            restartedCookies.getCookieStore().add(uri("/"), persistent);
            try (var restarted = HttpClient.newBuilder().cookieHandler(restartedCookies).build()) {
                assertThat(json.readTree(get(restarted, "/auth/me").body()).path("state").asText()).isEqualTo("ANONYMOUS");
            }
        }
    }

    @Test
    void issuesReadableCookieAndRotatesItAcrossLoginAndLogoutWithoutTokenRequests() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            var bootstrap = get(client, "/auth/me");
            assertThat(bootstrap.statusCode()).isEqualTo(200);
            var initial = csrfCookie(cookies);
            assertThat(initial.isHttpOnly()).isFalse();
            assertThat(initial.getPath()).isEqualTo("/");
            assertThat(bootstrap.headers().allValues("set-cookie"))
                .anySatisfy(header -> assertThat(header).contains("XSRF-TOKEN=", "Path=/", "SameSite=Lax"));

            String username = register(client, cookies);
            String beforeLogin = csrfCookie(cookies).getValue();
            login(client, cookies, username);
            String afterLogin = csrfCookie(cookies).getValue();
            assertThat(afterLogin).isNotEqualTo(beforeLogin);
            assertThat(cookies.getCookieStore().getCookies())
                .filteredOn(cookie -> cookie.getName().equals("JSESSIONID"))
                .isNotEmpty().allSatisfy(cookie -> assertThat(cookie.isHttpOnly()).isTrue());

            // Use the rotated login cookie immediately, without a GET in between.
            assertThat(post(client, cookies, "/auth/logout", "application/json", "{}").statusCode()).isEqualTo(204);
            String afterLogout = csrfCookie(cookies).getValue();
            assertThat(afterLogout).isNotEqualTo(afterLogin);
            // Logout supplied the next login's token, so no bootstrap request is needed.
            login(client, cookies, username);
            assertThat(csrfCookie(cookies).getValue()).isNotEqualTo(afterLogout);
        }
    }

    @Test
    void csrfCookieAloneAndMismatchedHeadersDoNotAuthorizeMutations() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            get(client, "/auth/me");
            String token = csrfCookie(cookies).getValue();
            for (String header : new String[]{"", "wrong-token"}) {
                var request = HttpRequest.newBuilder(uri("/auth/signup"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{}"));
                if (!header.isEmpty()) request.header("X-XSRF-TOKEN", header);
                assertThat(client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
            }
            // A header copied from a different browser is also insufficient without its cookie.
            try (var withoutCookies = HttpClient.newHttpClient()) {
                var request = HttpRequest.newBuilder(uri("/auth/signup"))
                    .header("X-XSRF-TOKEN", token).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{}"));
                assertThat(withoutCookies.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
            }
            // The matching cookie/header pair is accepted, and the token can be reused.
            signup(client, cookies);
            assertThat(csrfCookie(cookies).getValue()).isEqualTo(token);
            signup(client, cookies);
            assertThat(csrfCookie(cookies).getValue()).isEqualTo(token);
        }
    }

    @Test
    void incompleteRegistrationRequiresPasswordAndCodeBeforePersistentLogin() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String username = signup(client, cookies);
            assertThat(post(client, cookies, "/auth/login", "application/x-www-form-urlencoded",
                "username=" + username + "&password=incorrect").statusCode()).isEqualTo(401);
            var anonymous = json.readTree(get(client, "/auth/me").body());
            assertThat(anonymous.path("state").asText()).isEqualTo("ANONYMOUS");
            assertThat(anonymous.size()).isEqualTo(1);
            assertThat(get(client, "/users/" + username + "/confirmations").statusCode()).isEqualTo(401);

            pendingLogin(client, cookies, username);
            var pending = json.readTree(get(client, "/auth/me").body());
            assertThat(pending.path("state").asText()).isEqualTo("REGISTRATION_PENDING");
            assertThat(pending.path("username").asText()).isEqualTo(username);
            assertThat(pending.size()).isEqualTo(3);
            assertThat(pending.path("userId").asText()).isEqualTo(username);
            var status = get(client, "/users/" + username + "/confirmations");
            assertThat(status.statusCode()).isEqualTo(200);
            var details = json.readTree(status.body()).get(0);
            assertThat(details.path("email").asText()).isEqualTo(username + "@example.test");
            assertThat(details.path("expiresAt").asText()).isNotBlank();
            assertThat(details.has("token")).isFalse();
            assertThat(details.has("tokenHash")).isFalse();
            var user = json.readTree(get(client, "/users/" + username).body());
            assertThat(user.path("userId").asText()).isEqualTo(username);
            assertThat(user.path("emailVerified").asBoolean()).isFalse();
            assertThat(user.path("links").has("emailChange")).isFalse();
            assertThat(details.path("resendAfterSeconds").asLong()).isBetween(1L, 60L);
            assertThat(get(client, "/api/test/game").statusCode()).isEqualTo(403);
            assertThat(tokens.countByUsername(username)).isZero();
            assertThat(cookies.getCookieStore().getCookies()).noneMatch(cookie -> cookie.getName().equals("FIREFIGHTERS_LOGIN") && !cookie.hasExpired());
            assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now()).getFirst().tokenHash())
                .startsWith("$2a$").doesNotContain(latestCode(username));

            String csrfBefore = csrfCookie(cookies).getValue();
            var verified = post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", latestCode(username).toLowerCase(java.util.Locale.ROOT))));
            assertThat(verified.statusCode()).isEqualTo(303);
            assertThat(verified.headers().firstValue("Location")).contains("/web/profile");
            assertThat(csrfCookie(cookies).getValue()).isNotEqualTo(csrfBefore);
            assertThat(json.readTree(get(client, "/auth/me").body()).path("state").asText()).isEqualTo("AUTHENTICATED");
            assertThat(json.readTree(get(client, "/users/" + username + "/confirmations").body()).isEmpty()).isTrue();
            var game = get(client, "/api/test/game");
            assertThat(game.statusCode()).isEqualTo(200);
            assertThat(json.readTree(game.body()).path("status").asText()).isEqualTo("ready");
            assertThat(json.readTree(get(client, "/auth/me").body()).size()).isEqualTo(3);
            assertThat(tokens.countByUsername(username)).isEqualTo(1);
            assertThat(json.readTree(get(client, "/users/" + username).body()).path("emailVerified").asBoolean()).isTrue();
            assertThat(codes.findByUsernameAndPurpose(username, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
            assertThat(post(client, cookies, "/auth/me/verify", "application/json", "{}").statusCode()).isEqualTo(409);
        }
    }

    @Test
    void resendEnforcesDefaultCooldownAndKeepsThePreviousCodeValid() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String username = signup(client, cookies);
            String firstCode = latestCode(username);
            pendingLogin(client, cookies, username);
            var early = post(client, cookies, "/users/" + username + "/confirmations", "application/json", "{}");
            assertThat(early.statusCode()).isEqualTo(429);
            assertThat(Long.parseLong(early.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L, 60L);
            assertThat(json.readTree(early.body()).path("registration").path("resendAfterSeconds").asLong()).isBetween(1L, 60L);
            verify(mail, times(1)).send(any(SimpleMailMessage.class));

            allowResend(username);
            var resent = post(client, cookies, "/users/" + username + "/confirmations", "application/json", "{}");
            assertThat(resent.statusCode()).isEqualTo(201);
            assertThat(json.readTree(resent.body()).path("resendAfterSeconds").asLong()).isBetween(59L, 60L);
            String replacement = latestCode(username);
            assertThat(replacement).isNotEqualTo(firstCode);
            verify(mail, times(2)).send(any(SimpleMailMessage.class));
            assertThat(post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", firstCode))).statusCode()).isEqualTo(303);
            assertThat(codes.findByUsernameAndPurposeAndExpiresAtAfter(username, TokenPurpose.EMAIL_VERIFICATION, Instant.now())).isEmpty();
        }
    }

    @Test
    void expiredCodesAndExcessIncorrectAttemptsRequireANewCode() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            String username = signup(client, cookies);
            pendingLogin(client, cookies, username);
            String original = latestCode(username);
            expireAt(username, Instant.now().minusSeconds(1));
            assertThat(post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", original))).statusCode()).isEqualTo(400);
            expireAt(username, Instant.now().plusSeconds(600));
            for (int attempt = 0; attempt < 6; attempt++) {
                assertThat(post(client, cookies, "/auth/me/verify", "application/json", "{\"token\":\"!!!!!!!!!!\"}").statusCode()).isEqualTo(400);
            }
            assertThat(accounts.findById(username).orElseThrow().emailConfirmationAttempts()).isEqualTo(5);
            assertThat(post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", original))).statusCode()).isEqualTo(400);
            allowResend(username);
            assertThat(post(client, cookies, "/users/" + username + "/confirmations", "application/json", "{}").statusCode()).isEqualTo(201);
            assertThat(post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", latestCode(username)))).statusCode()).isEqualTo(303);
        }
    }

    @Test
    void invalidEmailDoesNotCreateAnAccountOrSendMail() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            get(client, "/auth/me");
            for (String email : new String[]{"", "not-an-email", "player@", "Someone <player@example.test>", "a@example.test\r\nBcc: other@example.test"}) {
                var payload = Map.of("username", "invalid_email", "password", "correct horse battery", "email", email);
                assertThat(post(client, cookies, "/auth/signup", "application/json", json.writeValueAsString(payload)).statusCode()).isEqualTo(400);
            }
            verifyNoInteractions(mail);
            assertThat(accounts.existsById("invalid_email")).isFalse();
        }
    }

    @Test
    void smtpFailureLeavesAPendingAccountAndRetriesWithoutRepeatingSignup() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            get(client, "/auth/me");
            String username = "smtp_" + UUID.randomUUID().toString().substring(0, 8);
            String payload = json.writeValueAsString(Map.of("username", username, "password", "correct horse battery", "email", username + "@example.test"));
            doThrow(new MailSendException("SMTP unavailable")).when(mail).send(any(SimpleMailMessage.class));
            assertThat(post(client, cookies, "/auth/signup", "application/json", payload).statusCode()).isEqualTo(201);
            assertThat(accounts.existsById(username)).isTrue();
            assertThat(delivery.deliverPending()).isEqualTo(1);
            assertThat(emails.findByUsername(username)).hasSize(1);
            assertThat(delivery.deliverPending()).isZero();
            pendingLogin(client, cookies, username);
            assertThat(json.readTree(get(client, "/users/" + username + "/confirmations").body()).get(0).path("email").asText())
                .isEqualTo(username + "@example.test");
            doNothing().when(mail).send(any(SimpleMailMessage.class));
            var queued = emails.findByUsername(username).getFirst();
            emails.save(queued.retryAt(Instant.now().minusSeconds(1)));
            assertThat(delivery.deliverPending()).isEqualTo(1);
            assertThat(post(client, cookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", latestCode(username)))).statusCode()).isEqualTo(303);
        }
    }

    @Test
    void concurrentResendsSendOnlyOneReplacementEmail() throws Exception {
        var cookies = cookies();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build();
             var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            String username = signup(client, cookies);
            pendingLogin(client, cookies, username);
            allowResend(username);
            var first = executor.submit(() -> post(client, cookies, "/users/" + username + "/confirmations", "application/json", "{}"));
            var second = executor.submit(() -> post(client, cookies, "/users/" + username + "/confirmations", "application/json", "{}"));
            assertThat(java.util.List.of(first.get().statusCode(), second.get().statusCode()))
                .containsExactlyInAnyOrder(201, 429);
            delivery.deliverPending();
            verify(mail, times(2)).send(any(SimpleMailMessage.class));
        }
    }

    @Test
    void aConfirmationCodeCannotBeUsedForAnotherAccount() throws Exception {
        var firstCookies = cookies();
        var secondCookies = cookies();
        try (var first = HttpClient.newBuilder().cookieHandler(firstCookies).build();
             var second = HttpClient.newBuilder().cookieHandler(secondCookies).build()) {
            String firstUser = signup(first, firstCookies);
            String secondUser = signup(second, secondCookies);
            pendingLogin(first, firstCookies, firstUser);
            assertThat(post(first, firstCookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", latestCode(secondUser)))).statusCode()).isEqualTo(400);
            assertThat(accounts.findById(firstUser).orElseThrow().emailVerified()).isFalse();
            assertThat(accounts.findById(secondUser).orElseThrow().emailVerified()).isFalse();
            assertThat(post(first, firstCookies, "/auth/me/verify", "application/json",
                json.writeValueAsString(Map.of("token", latestCode(firstUser)))).statusCode()).isEqualTo(303);
        }
    }

}
