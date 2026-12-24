package com.firefighters;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApplicationIntegrationTest {
    @LocalServerPort
    private int port;

    @Test
    void servesOpenApiAndSwaggerUiOverHttp() throws Exception {
        try (var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
            var response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            var document = JsonMapper.builder().build().readTree(response.body());
            assertThat(document.path("info").path("title").asText()).isEqualTo("Firefighters API");
            assertThat(document.path("paths").path("/public/info").path("get").path("responses").has("200")).isTrue();
            assertThat(document.path("paths").has("/auth/login")).isTrue();
            assertThat(document.path("paths").has("/auth/logout")).isTrue();
            var loginError = document.path("paths").path("/auth/login").path("post").path("responses").path("401")
                .path("content").path("application/json").path("schema").path("properties");
            assertThat(loginError.has("remainingAttempts")).isTrue();
            assertThat(loginError.has("lockoutUntil")).isTrue();
            assertThat(document.path("paths").has("/auth/csrf")).isFalse();
            for (String endpoint : new String[]{"/auth/signup", "/auth/me", "/auth/me/verify", "/users/{userid}", "/users/{userid}/confirmations", "/users/{userid}/email-change", "/users/{userid}/password-recovery", "/users/{userid}/password-recovery/reset"}) {
                assertThat(document.path("paths").has(endpoint)).isTrue();
            }
            for (String oldPath : new String[]{"/signup", "/signup/status", "/signup/confirm", "/signup/resend", "/api/profile", "/auth/password-recovery", "/auth/password-recovery/reset", "/api/auth/me", "/api/signup", "/api/info", "/api/games/preview"}) {
                assertThat(document.path("paths").has(oldPath)).isFalse();
            }
            assertThat(document.path("paths").path("/auth/signup").path("post").path("responses").has("201")).isTrue();
            assertThat(document.path("paths").path("/auth/me/verify").path("post").path("responses").has("303")).isTrue();
            assertThat(document.path("paths").path("/users/{userid}/confirmations").path("post").path("responses").has("201")).isTrue();
            assertThat(document.path("paths").path("/users/{userid}/email-change").path("delete").path("responses").has("204")).isTrue();
            var loginProperties = document.path("components").path("schemas").path("LoginState").path("properties");
            assertThat(loginProperties.size()).isEqualTo(3);
            assertThat(loginProperties.has("userId")).isTrue();
            assertThat(loginProperties.has("state")).isTrue();
            assertThat(loginProperties.has("username")).isTrue();
            assertThat(document.path("paths").has("/public/games/preview")).isTrue();
            assertThat(document.path("components").path("schemas").path("ApplicationInfo").path("properties").has("name")).isTrue();
            assertThat(document.path("servers").get(0).path("url").asText()).isEqualTo("/");

            var yamlResponse = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs.yaml")).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertThat(yamlResponse.statusCode()).isEqualTo(200);
            var yamlDocument = new Yaml(new SafeConstructor(new LoaderOptions())).load(yamlResponse.body());
            tools.jackson.databind.JsonNode yamlTree = JsonMapper.builder().build().valueToTree(yamlDocument);
            assertThat(yamlTree).isEqualTo(document);

            var ui = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/swagger-ui.html")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(ui.statusCode()).isEqualTo(200);
            assertThat(ui.body()).contains("Swagger UI");
            var config = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs/swagger-config")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(config.statusCode()).isEqualTo(200);
            assertThat(JsonMapper.builder().build().readTree(config.body()).path("url").asText()).isEqualTo("/v3/api-docs");

            // Export only after the generated specification and Swagger configuration pass validation.
            var output = Path.of(System.getProperty("firefighters.openapi.output", "target/openapi/firefighters-api.yaml"));
            Files.createDirectories(output.toAbsolutePath().getParent());
            Files.writeString(output, yamlResponse.body(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void servesApplicationInfoAndHealthOverHttp() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var mapper = JsonMapper.builder().build();
            var info = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/public/info")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(info.statusCode()).isEqualTo(200);
            var body = mapper.readTree(info.body());
            assertThat(body.path("name").asText()).isEqualTo("Firefighters");
            assertThat(body.path("status").asText()).isEqualTo("ready");
            var health = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(health.statusCode()).isEqualTo(200);
            assertThat(mapper.readTree(health.body()).path("status").asText()).isEqualTo("UP");
        }
    }
}
