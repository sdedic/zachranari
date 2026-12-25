package com.firefighters.core.spring;

import com.firefighters.auth.AccountManagement;
import com.firefighters.auth.dao.RegistrationEmailRepository;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebResourcesIntegrationTest {
    private static final String PRIVATE = "/web/private/graphics/player.txt";
    private static final String PASSWORD = "correct horse battery";
    @LocalServerPort int port;
    @Autowired AccountManagement management;
    @Autowired RegistrationEmailRepository emails;

    @AfterEach void clearQueue() { emails.deleteAll(); }

    @Test
    void publicResourcesAreAvailableWithoutAuthenticationButPrivateResourcesAreNot() throws Exception {
        try (var browser = browser()) {
            var response = browser.get("/web/resources/public.txt");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("Public web resource.\n");
            assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/plain");
            assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("public");
            assertThat(browser.head("/web/resources/public.txt").statusCode()).isEqualTo(200);
            assertThat(browser.get(PRIVATE).statusCode()).isEqualTo(401);
            assertThat(browser.head(PRIVATE).statusCode()).isEqualTo(401);
            assertThat(browser.get("/web/private").statusCode()).isEqualTo(401);
            assertThat(browser.get("/web/resources/missing.txt").statusCode()).isEqualTo(404);
            assertThat(browser.get("/private/graphics/player.txt").statusCode()).isEqualTo(401);
            // Public resources must not provide a second URL for private classpath files.
            assertThat(browser.get("/web/resources/private/graphics/player.txt").statusCode()).isEqualTo(404);
        }
    }

    @Test
    void pendingRegistrationCannotReadPrivateResources() throws Exception {
        String username = register(false);
        try (var browser = browser()) {
            assertThat(browser.login(username).statusCode()).isEqualTo(204);
            assertThat(browser.get("/web/resources/public.txt").statusCode()).isEqualTo(200);
            assertThat(browser.get(PRIVATE).statusCode()).isEqualTo(403);
            assertThat(browser.head(PRIVATE).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void confirmedPlayersCanReadPrivateResourcesWithoutCachingAndLoseAccessAfterLogout() throws Exception {
        String username = register(true);
        try (var browser = browser()) {
            assertThat(browser.login(username).statusCode()).isEqualTo(204);
            var response = browser.get(PRIVATE);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("Confirmed-player web resource.\n");
            assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store").doesNotContain("public");
            assertThat(browser.head(PRIVATE).statusCode()).isEqualTo(200);
            assertThat(browser.get("/web/private/missing.txt").statusCode()).isEqualTo(404);
            assertThat(browser.post("/auth/logout", "").statusCode()).isEqualTo(204);
            assertThat(browser.get(PRIVATE).statusCode()).isEqualTo(401);
        }
    }

    private String register(boolean confirmed) {
        String username = "web_" + UUID.randomUUID().toString().substring(0, 8);
        management.register(username, PASSWORD, username + "@example.test");
        if (confirmed) management.confirmEmail(username, emails.findByUsername(username).getFirst().token());
        return username;
    }

    private Browser browser() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var browser = new Browser(HttpClient.newBuilder().cookieHandler(cookies).build(), cookies, "http://localhost:" + port);
        browser.get("/auth/me");
        return browser;
    }

    private record Browser(HttpClient client, CookieManager cookies, String origin) implements AutoCloseable {
        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(URI.create(origin + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> head(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(URI.create(origin + path)).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String body) throws Exception {
            String csrf = cookies.getCookieStore().getCookies().stream().filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .findFirst().orElseThrow().getValue();
            return client.send(HttpRequest.newBuilder(URI.create(origin + path)).header("X-XSRF-TOKEN", csrf)
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> login(String username) throws Exception {
            return post("/auth/login", "username=" + username + "&password="
                + java.net.URLEncoder.encode(PASSWORD, java.nio.charset.StandardCharsets.UTF_8));
        }

        @Override public void close() { client.close(); }
    }
}
