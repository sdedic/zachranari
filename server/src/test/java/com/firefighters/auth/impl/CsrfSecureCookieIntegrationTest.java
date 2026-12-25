package com.firefighters.auth.impl;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "firefighters.auth.secure-cookies=true")
@ActiveProfiles("test")
class CsrfSecureCookieIntegrationTest {
    @LocalServerPort int port;

    @Test
    void csrfCookieIsSecureButReadableByTheClientWhenSecureCookiesAreEnabled() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/auth/me")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            var csrfCookie = response.headers().allValues("set-cookie").stream()
                .filter(cookie -> cookie.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow();
            assertThat(csrfCookie).contains("Secure", "SameSite=Lax", "Path=/").doesNotContain("HttpOnly");
        }
    }
}
