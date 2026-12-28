package com.firefighters;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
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
            assertErrorContracts(document);
            assertGameContracts(document);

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

    private static void assertErrorContracts(JsonNode document) {
        var expected = Map.ofEntries(
            Map.entry("get /public/info", Set.of("200")),
            Map.entry("get /public/games/preview", Set.of("200")),
            Map.entry("get /games", Set.of("200", "400", "401", "403")),
            Map.entry("post /games", Set.of("201", "400", "401", "403", "409")),
            Map.entry("get /games/current", Set.of("303", "401", "403", "404")),
            Map.entry("get /games/{id}", Set.of("200", "401", "403", "404")),
            Map.entry("get /games/{id}/setup", Set.of("200", "401", "403", "404")),
            Map.entry("get /games/options/defaults", Set.of("200", "400", "401", "403")),
            Map.entry("get /games/options/specialists", Set.of("200", "401", "403")),
            Map.entry("get /auth/me", Set.of("200")),
            Map.entry("post /auth/login", Set.of("204", "401", "403")),
            Map.entry("post /auth/logout", Set.of("204", "403")),
            Map.entry("post /auth/signup", Set.of("201", "400", "403", "409")),
            Map.entry("post /auth/me/verify", Set.of("303", "400", "401", "403", "404", "409")),
            Map.entry("get /users/{userid}/confirmations", Set.of("200", "401", "404")),
            Map.entry("post /users/{userid}/confirmations", Set.of("201", "401", "403", "404", "409", "429")),
            Map.entry("get /users/{userid}", Set.of("200", "401", "403", "404")),
            Map.entry("post /users/{userid}", Set.of("200", "400", "401", "403", "404", "409", "429")),
            Map.entry("get /users/{userid}/email-change", Set.of("200", "401", "403", "404")),
            Map.entry("delete /users/{userid}/email-change", Set.of("204", "401", "403", "404", "409")),
            Map.entry("post /users/{userid}/password-recovery", Set.of("202", "403")),
            Map.entry("post /users/{userid}/password-recovery/reset", Set.of("204", "400", "403")));
        expected.forEach((endpoint, codes) -> {
            var parts = endpoint.split(" ", 2);
            var responses = document.path("paths").path(parts[1]).path(parts[0]).path("responses");
            assertThat(responses.properties().stream().map(Map.Entry::getKey).toList())
                .as("Response statuses for %s", endpoint).containsExactlyInAnyOrderElementsOf(codes);
            for (String code : new String[]{"401", "403"}) {
                if (responses.has(code) && !(endpoint.equals("post /auth/login") && code.equals("401"))) {
                    var error = responses.path(code);
                    if (code.equals("401") || !parts[1].equals("/auth/logout") && !parts[1].equals("/auth/login")) {
                        assertThat(error.path("$ref").asText()).isEqualTo("#/components/responses/"
                            + (code.equals("401") ? "AuthenticationRequired" : "Forbidden"));
                    }
                    var content = resolveResponse(document, error).path("content");
                    for (var mediaType : content) {
                        assertThat(mediaType.has("schema")).as("Unspecified error schema: %s %s", endpoint, code).isFalse();
                    }
                }
            }
        });
        var profile = document.path("paths").path("/users/{userid}").path("post").path("responses");
        var alternatives = profile.path("400").path("content").path("application/json").path("schema").path("anyOf");
        assertThat(alternatives.isArray()).isTrue();
        assertThat(alternatives.toString()).contains("#/components/schemas/ApiError", "#/components/schemas/PasswordFailure");
        assertThat(profile.path("200").path("content").toString()).contains("#/components/schemas/UserProfile");
        for (String path : new String[]{"/users/{userid}", "/users/{userid}/confirmations"}) {
            var cooldown = resolveResponse(document,
                document.path("paths").path(path).path("post").path("responses").path("429"));
            assertThat(cooldown.path("content").path("application/json").path("schema").path("$ref").asText())
                .isEqualTo("#/components/schemas/ApiError");
            assertThat(cooldown.path("headers").path("Retry-After").path("schema").path("type").asText()).isEqualTo("integer");
            assertThat(cooldown.path("headers").path("Retry-After").path("required").asBoolean()).isFalse();
        }
        assertThat(document.path("paths").path("/auth/signup").path("post").path("responses").path("201")
            .path("headers").has("Location")).isTrue();
        assertThat(document.path("paths").path("/auth/me/verify").path("post").path("responses").path("303")
            .path("headers").has("Location")).isTrue();
        var confirmationResponses = document.path("paths").path("/users/{userid}/confirmations").path("post").path("responses");
        assertThat(confirmationResponses.path("404").path("$ref").asText())
            .isEqualTo("#/components/responses/AccountNotFound");
        assertThat(confirmationResponses.path("429").path("$ref").asText())
            .isEqualTo("#/components/responses/ConfirmationCooldown");
        assertThat(resolveResponse(document, confirmationResponses.path("404")).path("content")
            .path("application/json").path("schema").path("$ref").asText()).isEqualTo("#/components/schemas/ApiError");
        assertThat(profile.path("429").path("description").asText()).isEqualTo("Email confirmation resend cooldown is active");
        assertThat(document.path("paths").path("/users/{userid}/email-change").path("get").path("responses")
            .path("404").path("content").path("application/json").path("schema").has("anyOf")).isTrue();
        assertLocalReferencesResolve(document, document);
    }

    private static void assertGameContracts(JsonNode document) {
        for (String endpoint : new String[]{"post /games", "get /games/current"}) {
            var parts = endpoint.split(" ", 2);
            var operation = document.path("paths").path(parts[1]).path(parts[0]);
            String status = parts[0].equals("post") ? "201" : "303";
            var location = operation.path("responses").path(status).path("headers").path("Location");
            assertThat(location.path("required").asBoolean()).isTrue();
            assertThat(location.path("schema").path("type").asText()).isEqualTo("string");
            assertThat(location.path("schema").path("format").asText()).isEqualTo("uri-reference");
        }
        var listing = document.path("paths").path("/games").path("get");
        assertThat(listing.path("responses").path("200").path("content").path("application/json")
            .path("schema").path("$ref").asText()).isEqualTo("#/components/schemas/GamePage");
        var parameterNames = new java.util.ArrayList<String>();
        for (var parameter : listing.path("parameters")) {
            String name = parameter.path("name").asText();
            parameterNames.add(name);
            if (Set.of("offset", "size", "minAvailable").contains(name)) {
                assertThat(parameter.path("schema").path("type").asText()).isEqualTo("integer");
            }
            if (name.equals("offset")) {
                assertThat(parameter.path("schema").path("default").asLong()).isZero();
                assertThat(parameter.path("schema").path("minimum").asLong()).isZero();
                assertThat(parameter.path("schema").path("format").asText()).isEqualTo("int64");
            }
            if (name.equals("size")) {
                assertThat(parameter.path("schema").path("default").asInt()).isEqualTo(20);
                assertThat(parameter.path("schema").path("minimum").asInt()).isEqualTo(1);
                assertThat(parameter.path("schema").path("maximum").asInt()).isEqualTo(100);
            }
            if (name.equals("sort")) assertThat(parameter.path("schema").path("default").asText()).isEqualTo("createdAt");
            if (name.equals("direction")) {
                assertThat(parameter.path("schema").path("default").asText()).isEqualTo("desc");
                assertThat(resolveResponse(document, parameter.path("schema")).path("enum")).isEqualTo(
                    JsonMapper.builder().build().valueToTree(java.util.List.of("asc", "desc")));
            }
        }
        assertThat(parameterNames).containsExactlyInAnyOrder("offset", "size", "sort", "direction", "phase", "ownerId", "mode", "difficulty", "name", "minAvailable");
        var schemas = document.path("components").path("schemas");
        assertThat(schemas.path("GamePage").path("properties").propertyNames())
            .containsExactlyInAnyOrder("content", "offset", "size", "totalElements");
        assertThat(schemas.path("GamePage").path("properties").path("content").path("items").path("$ref").asText())
            .isEqualTo("#/components/schemas/GameSummary");
        assertThat(schemas.path("GameSetup").path("properties").propertyNames())
            .containsExactlyInAnyOrder("version", "core", "options");
        assertThat(schemas.path("GameFailureResponse").path("properties").propertyNames())
            .containsExactlyInAnyOrder("code", "message", "issues", "data");
        assertThat(document.path("paths").path("/games").path("post").path("requestBody").path("required").asBoolean()).isFalse();
        var successes = Map.of(
            "post /games", "GameSummary", "get /games/{id}", "GameSummary",
            "get /games/{id}/setup", "GameSetup", "get /games/options/defaults", "GameConfig");
        successes.forEach((endpoint, schema) -> {
            var parts = endpoint.split(" ", 2);
            String status = parts[0].equals("post") ? "201" : "200";
            var response = document.path("paths").path(parts[1]).path(parts[0]).path("responses").path(status);
            assertThat(response.path("content").path("application/json").path("schema").path("$ref").asText())
                .isEqualTo("#/components/schemas/" + schema);
        });
        assertThat(document.path("paths").path("/games/current").path("get").path("responses").path("303").has("content"))
            .isFalse();
        assertThat(document.path("paths").path("/games/options/specialists").path("get").path("responses")
            .path("200").path("content").path("application/json").path("schema").path("items").path("$ref").asText())
            .isEqualTo("#/components/schemas/Specialist");
        var defaultsParameters = document.path("paths").path("/games/options/defaults").path("get").path("parameters");
        for (var parameter : defaultsParameters) {
            assertThat(parameter.path("required").asBoolean()).isEqualTo(parameter.path("name").asText().equals("mode"));
        }
        var requiredFields = Map.of(
            "GameSetup", Set.of("version", "core", "options"),
            "GameConfig", Set.of("core", "options"),
            "GamePage", Set.of("content", "offset", "size", "totalElements"),
            "GameFailureResponse", Set.of("code", "message", "issues"),
            "GameSettings", Set.of("players", "humans", "aiCount", "aiPolicy", "firefighters", "mode", "randomRoles"),
            "GameSummary", Set.of("id", "ownerId", "phase", "createdAt", "updatedAt", "name", "players", "humans",
                "aiCount", "aiPolicy", "firefighters", "mode", "difficulty", "randomRoles", "available"));
        requiredFields.forEach((name, fields) -> {
            var actual = new java.util.HashSet<String>();
            for (var field : schemas.path(name).path("required")) actual.add(field.asText());
            assertThat(actual).as("Required fields of %s", name).containsExactlyInAnyOrderElementsOf(fields);
        });
        assertThat(schemas.path("GameSummary").path("properties").propertyNames())
            .containsExactlyInAnyOrderElementsOf(requiredFields.get("GameSummary"));
        assertThat(schemas.path("GameFailureResponse").path("properties").path("data").path("$ref").asText())
            .isEqualTo("#/components/schemas/GameSummary");
        for (String name : new String[]{"SetupOptions", "GameplayOptions"}) {
            for (var property : schemas.path(name).path("properties")) {
                assertThat(property.path("type").toString()).as("Nullable override in %s", name).contains("\"null\"");
            }
        }
        for (String field : new String[]{"params", "locale"}) {
            assertThat(schemas.path("DataFieldMessage").path("properties").path(field).path("type").toString()).contains("\"null\"");
        }
        for (var parameter : listing.path("parameters")) {
            if (parameter.path("name").asText().equals("sort")) {
                var sortFields = new java.util.HashSet<String>();
                for (var value : resolveResponse(document, parameter.path("schema")).path("enum")) sortFields.add(value.asText());
                assertThat(sortFields).containsExactlyInAnyOrderElementsOf(requiredFields.get("GameSummary"));
            }
        }
        assertThat(schemas.path("SetupOptions").path("properties").path("roles").path("items").path("type").asText())
            .isEqualTo("string");
        for (String name : new String[]{"GameSettings", "GameSummary"}) {
            var difficulty = schemas.path(name).path("properties").path("difficulty");
            assertThat(difficulty.path("anyOf").path(0).path("$ref").asText())
                .as("Named nullable difficulty in %s: %s", name, difficulty).isEqualTo("#/components/schemas/Difficulty");
            assertThat(difficulty.path("anyOf").path(1).path("type").asText()).isEqualTo("null");
        }
        var queryEnums = Map.of("mode", "GameMode", "difficulty", "Difficulty", "phase", "GamePhase",
            "sort", "GameSortField", "direction", "SortDirection");
        for (var parameter : listing.path("parameters")) {
            String schema = queryEnums.get(parameter.path("name").asText());
            if (schema != null) {
                assertThat(parameter.path("schema").path("$ref").asText()).isEqualTo("#/components/schemas/" + schema);
                assertThat(parameter.path("schema").has("enum")).isFalse();
            }
        }
        for (var parameter : defaultsParameters) {
            String schema = parameter.path("name").asText().equals("mode") ? "GameMode" : "Difficulty";
            assertThat(parameter.path("schema").path("$ref").asText()).isEqualTo("#/components/schemas/" + schema);
        }
        var enumValues = Map.of(
            "GameMode", java.util.List.of("FAMILY", "REGULAR"),
            "Difficulty", java.util.List.of("FAMILY", "BASIC", "ADVANCED", "HERO"),
            "AiPolicy", java.util.List.of("REPLACE", "STRICT", "AUTOFILL"),
            "GamePhase", java.util.List.of("setup", "advertised", "running", "terminated", "abandoned"),
            "SortDirection", java.util.List.of("asc", "desc"));
        enumValues.forEach((name, values) -> {
            assertThat(schemas.path(name).path("type").asText()).as("Shared enum %s", name).isEqualTo("string");
            assertThat(schemas.path(name).path("enum")).isEqualTo(JsonMapper.builder().build().valueToTree(values));
        });
        for (String name : new String[]{"GameSettings", "GameSummary"}) {
            var properties = schemas.path(name).path("properties");
            assertThat(properties.path("mode").path("$ref").asText()).isEqualTo("#/components/schemas/GameMode");
            assertThat(properties.path("aiPolicy").path("$ref").asText()).isEqualTo("#/components/schemas/AiPolicy");
        }
        assertThat(schemas.path("GameSummary").path("properties").path("phase").path("$ref").asText())
            .isEqualTo("#/components/schemas/GamePhase");
        for (String path : new String[]{"/games", "/games/{id}", "/games/current", "/games/{id}/setup", "/games/options/defaults"}) {
            for (var operation : document.path("paths").path(path)) {
                for (var response : operation.path("responses").properties()) {
                    if (Set.of("400", "404", "409").contains(response.getKey())) {
                        assertThat(response.getValue().path("content").path("application/json").path("schema").path("$ref").asText())
                            .isEqualTo("#/components/schemas/GameFailureResponse");
                    }
                }
            }
        }
    }

    private static JsonNode resolveResponse(JsonNode document, JsonNode response) {
        return response.has("$ref") ? document.at(response.path("$ref").asText().substring(1)) : response;
    }

    private static void assertLocalReferencesResolve(JsonNode document, JsonNode node) {
        if (node.has("$ref")) {
            String reference = node.path("$ref").asText();
            assertThat(reference).startsWith("#/");
            assertThat(document.at(reference.substring(1)).isMissingNode()).as("Reference %s", reference).isFalse();
        }
        for (var child : node) assertLocalReferencesResolve(document, child);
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
