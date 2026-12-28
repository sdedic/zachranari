package com.firefighters.game.rest;

import com.firefighters.auth.dao.Account;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.core.DataFieldMessage;
import com.firefighters.game.GamePhase;
import com.firefighters.game.GameService;
import com.firefighters.game.dao.GameRepository;
import com.firefighters.game.dao.Game;
import com.firefighters.setup.AiPolicy;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GameApiIntegrationTest {
    private static final String PASSWORD = "correct horse battery";
    @LocalServerPort int port;
    @Autowired AccountRepository accounts;
    @Autowired GameRepository games;
    @Autowired PasswordEncoder passwords;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean GameService service;

    @Test
    void createsThenLocatesAndReadsWithoutChangingStorage() throws Exception {
        var owner = login(true);
        assertError(owner.get("/games/current"), 404, "game.noActiveGame");
        var response = owner.post("/games", "", true);
        assertThat(response.statusCode()).isEqualTo(201);
        var created = body(response);
        String id = created.path("id").asText();
        String location = "/games/" + id;
        assertThat(response.headers().firstValue("Location")).contains(location);
        assertThat(created.size()).isEqualTo(15);
        assertThat(created.path("ownerId").asText()).isEqualTo(owner.username());
        assertThat(created.path("phase").asText()).isEqualTo("setup");
        assertThat(created.has("options")).isFalse();
        var stored = games.findById(id).orElseThrow();
        byte[] config = config(id);
        var current = owner.get("/games/current");
        assertThat(current.statusCode()).isEqualTo(303);
        assertThat(current.headers().firstValue("Location")).contains(location);
        assertThat(current.body()).isEmpty();
        var summary = owner.get(location);
        assertThat(summary.statusCode()).isEqualTo(200);
        assertThat(body(summary)).isEqualTo(created);
        var setup = owner.get(location + "/setup");
        assertThat(setup.statusCode()).isEqualTo(200);
        var full = body(setup);
        assertThat(full.size()).isEqualTo(3);
        assertThat(full.path("version").asLong()).isEqualTo(stored.version());
        assertThat(full.path("core").path("humans").asInt()).isEqualTo(1);
        assertThat(full.path("options").path("setup").path("explosions").isNull()).isTrue();
        var duplicate = owner.post("/games", "", true);
        assertError(duplicate, 409, "game.activeOwnership");
        assertThat(body(duplicate).path("data")).isEqualTo(created);
        var after = games.findById(id).orElseThrow();
        assertThat(after.version()).isEqualTo(stored.version());
        assertThat(after.updatedAt()).isEqualTo(stored.updatedAt());
        assertThat(config(id)).isEqualTo(config);
    }

    @Test
    void validatesCreationAndQueriesAndServesIndependentCatalogs() throws Exception {
        var owner = login(true);
        for (String invalid : new String[]{"{", "{}", "{\"players\":\"invalid\"}"}) {
            var malformed = owner.post("/games", invalid, true);
            assertError(malformed, 400, "game.invalidInput");
            assertThat(body(malformed).path("issues").isEmpty()).isTrue();
        }
        var invalid = new GameSettings("Invalid", 0, 99, 0, AiPolicy.AUTOFILL, 5,
            GameMode.REGULAR, Difficulty.BASIC, false);
        var rejected = owner.post("/games", json.writeValueAsString(invalid), true);
        assertError(rejected, 400, "game.invalidSettings");
        assertThat(body(rejected).path("issues").toString()).contains("core.players");
        assertThat(games.findActiveByOwnerId(owner.username())).isEmpty();
        var queryIssues = Map.of(
            "", new DataFieldMessage("required", "mode"),
            "?mode=", new DataFieldMessage("required", "mode"),
            "?mode=unknown", new DataFieldMessage("typeMismatch", "mode"),
            "?mode=FAMILY&level=unknown", new DataFieldMessage("typeMismatch", "level"));
        for (var query : queryIssues.entrySet()) {
            var response = owner.get("/games/options/defaults" + query.getKey());
            assertError(response, 400, "game.invalidInput");
            assertThat(body(response).path("issues")).isEqualTo(json.valueToTree(List.of(query.getValue())));
        }
        var defaults = owner.get("/games/options/defaults?mode=REGULAR");
        assertThat(defaults.statusCode()).isEqualTo(200);
        assertThat(body(defaults).path("core").path("difficulty").asText()).isEqualTo("BASIC");
        assertThat(body(defaults).size()).isEqualTo(2);
        var selected = owner.get("/games/options/defaults?mode=FAMILY&level=HERO");
        assertThat(selected.statusCode()).isEqualTo(200);
        assertThat(body(selected).path("core").path("difficulty").asText()).isEqualTo("HERO");
        var specialists = owner.get("/games/options/specialists");
        assertThat(specialists.statusCode()).isEqualTo(200);
        assertThat(body(specialists).isArray()).isTrue();
        assertThat(body(specialists).isEmpty()).isFalse();
        assertThat(games.findActiveByOwnerId(owner.username())).isEmpty();
        var settings = new GameSettings("Custom", 4, 99, 1, AiPolicy.AUTOFILL, 5,
            GameMode.REGULAR, null, false);
        var created = owner.post("/games", json.writeValueAsString(settings), true);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(body(created).path("humans").asInt()).isEqualTo(1);
        assertThat(body(created).path("name").asText()).isEqualTo("Custom");
        assertThat(body(created).path("difficulty").asText()).isEqualTo("BASIC");
    }

    @Test
    void requiresConfirmedAuthenticationAndCsrfWhilePreservingPublicPreview() throws Exception {
        var anonymous = browser(null);
        var pending = login(false);
        var player = login(true);
        for (String path : new String[]{"/games", "/games/current", "/games/missing", "/games/missing/setup",
            "/games/options/defaults?mode=FAMILY", "/games/options/specialists"}) {
            assertThat(anonymous.get(path).statusCode()).as(path).isEqualTo(401);
            assertThat(pending.get(path).statusCode()).as(path).isEqualTo(403);
        }
        assertThat(anonymous.post("/games", "", true).statusCode()).isEqualTo(401);
        assertThat(pending.post("/games", "", true).statusCode()).isEqualTo(403);
        assertThat(player.post("/games", "", false).statusCode()).isEqualTo(403);
        assertThat(games.findActiveByOwnerId(pending.username())).isEmpty();
        assertThat(games.findActiveByOwnerId(player.username())).isEmpty();
        assertThat(pending.get("/auth/me").statusCode()).isEqualTo(200);
        var preview = anonymous.get("/public/games/preview");
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(body(preview).isEmpty()).isTrue();
    }

    @Test
    void restrictsPrivateSetupAndAllowsConfirmedReadsInAllLaterPhases() throws Exception {
        var owner = login(true);
        var other = login(true);
        String id = body(owner.post("/games", "", true)).path("id").asText();
        String path = "/games/" + id;
        assertError(other.get(path), 403, "game.forbidden");
        assertError(other.get(path + "/setup"), 403, "game.forbidden");
        for (String suffix : new String[]{"", "/setup"}) {
            assertError(other.get("/games/" + UUID.randomUUID() + suffix), 404, "game.notFound");
        }
        var anonymous = browser(null);
        var pending = login(false);
        for (var phase : List.of(GamePhase.ADVERTISED, GamePhase.RUNNING, GamePhase.TERMINATED, GamePhase.ABANDONED)) {
            var stored = games.save(games.findById(id).orElseThrow().withPhase(phase));
            byte[] before = config(id);
            for (String suffix : List.of("", "/setup")) {
                var expected = owner.get(path + suffix);
                var response = other.get(path + suffix);
                assertThat(expected.statusCode()).isEqualTo(200);
                assertThat(response.statusCode()).as(phase + suffix).isEqualTo(200);
                assertThat(body(response)).isEqualTo(body(expected));
                assertThat(anonymous.get(path + suffix).statusCode()).isEqualTo(401);
                assertThat(pending.get(path + suffix).statusCode()).isEqualTo(403);
            }
            var listed = body(other.get("/games?ownerId=" + owner.username() + "&phase=" + phase.value()));
            assertThat(listed.path("content")).isEqualTo(json.valueToTree(List.of(stored.summary())));
            assertThat(listed.path("totalElements").asInt()).isEqualTo(1);
            var after = games.findById(id).orElseThrow();
            assertThat(after.version()).isEqualTo(stored.version());
            assertThat(after.updatedAt()).isEqualTo(stored.updatedAt());
            assertThat(config(id)).isEqualTo(before);
        }
        assertError(owner.get("/games/current"), 404, "game.noActiveGame");
    }

    @Test
    void listsVisibleSummaryPagesAndCombinesFilters() throws Exception {
        var owner = login(true);
        var other = login(true);
        String prefix = UUID.randomUUID().toString();
        var history = listingGame(owner.username(), prefix + " A", GamePhase.TERMINATED, GameMode.FAMILY);
        var setup = listingGame(owner.username(), prefix + " B", GamePhase.SETUP, GameMode.REGULAR);
        var advertised = listingGame(other.username(), prefix + " C", GamePhase.ADVERTISED, GameMode.REGULAR);
        String query = "/games?name=" + prefix;
        var first = owner.get(query + "&offset=0&size=2&sort=name&direction=asc");
        assertThat(first.statusCode()).isEqualTo(200);
        var page = body(first);
        assertThat(page.path("offset").asInt()).isZero();
        assertThat(page.path("size").asInt()).isEqualTo(2);
        assertThat(page.path("totalElements").asInt()).isEqualTo(3);
        assertThat(page.has("page")).isFalse();
        assertThat(page.has("totalPages")).isFalse();
        assertThat(page.path("content")).isEqualTo(json.valueToTree(List.of(history.summary(), setup.summary())));
        var second = body(owner.get(query + "&offset=2&size=2&sort=name&direction=asc"));
        assertThat(second.path("content")).isEqualTo(json.valueToTree(List.of(advertised.summary())));
        assertThat(second.path("offset").asLong()).isEqualTo(2);
        var nonAligned = body(owner.get(query + "&offset=1&size=2&sort=name&direction=asc"));
        assertThat(nonAligned.path("content")).isEqualTo(json.valueToTree(List.of(setup.summary(), advertised.summary())));
        assertThat(nonAligned.path("offset").asLong()).isEqualTo(1);
        var maximumSize = owner.get(query + "&size=100");
        assertThat(maximumSize.statusCode()).isEqualTo(200);
        assertThat(body(maximumSize).path("size").asInt()).isEqualTo(100);
        var descending = body(owner.get(query + "&sort=name&direction=desc&size=1"));
        assertThat(descending.path("content").get(0).path("id").asText()).isEqualTo(advertised.id());
        var defaultDirection = body(owner.get(query + "&sort=name&size=1"));
        assertThat(defaultDirection.path("content")).isEqualTo(descending.path("content"));
        var filtered = body(owner.get(query + "&phase=advertised&ownerId=" + other.username()
            + "&mode=REGULAR&difficulty=BASIC&minAvailable=3"));
        assertThat(filtered.path("content")).isEqualTo(json.valueToTree(List.of(advertised.summary())));
        assertThat(filtered.path("totalElements").asInt()).isEqualTo(1);
        var hidden = body(other.get(query + "&ownerId=" + owner.username() + "&phase=setup"));
        assertThat(hidden.path("content").isEmpty()).isTrue();
        assertThat(hidden.path("totalElements").asInt()).isZero();
        var empty = body(owner.get(query + "&offset=2147483648"));
        assertThat(empty.path("content").isEmpty()).isTrue();
        assertThat(empty.path("totalElements").asInt()).isEqualTo(3);
        assertThat(games.findById(setup.id()).orElseThrow().version()).isEqualTo(setup.version());
    }

    @Test
    void rejectsInvalidListingParametersWithFieldIssues() throws Exception {
        var owner = login(true);
        var invalid = Map.ofEntries(
            Map.entry("offset=-1", "offset"), Map.entry("offset=bad", "offset"),
            Map.entry("size=0", "size"), Map.entry("size=101", "size"),
            Map.entry("sort=version", "sort"), Map.entry("direction=wrong", "direction"),
            Map.entry("sort=name,asc", "sort"), Map.entry("phase=private", "phase"),
            Map.entry("mode=unknown", "mode"), Map.entry("minAvailable=-1", "minAvailable"));
        for (var query : invalid.entrySet()) {
            var response = owner.get("/games?" + query.getKey());
            assertError(response, 400, "game.invalidInput");
            assertThat(body(response).path("issues").get(0).path("field").asText()).isEqualTo(query.getValue());
        }
    }

    private Game listingGame(String ownerId, String name, GamePhase phase, GameMode mode) {
        var settings = new GameSettings(name, 4, 1, 0, AiPolicy.AUTOFILL, 5, mode, Difficulty.BASIC, false);
        var created = service.create(ownerId, settings);
        return games.save(games.findById(created.id()).orElseThrow().withPhase(phase));
    }

    @Test
    void unrelatedGamePersistenceFailuresDoNotBecomeAccountConflicts() throws Exception {
        var owner = login(true);
        doThrow(new DataIntegrityViolationException("simulated unrelated constraint"))
            .when(service).create(eq(owner.username()), isNull());
        var response = owner.post("/games", "", true);
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("registration", "email may already", "simulated unrelated constraint");
        assertThat(games.findActiveByOwnerId(owner.username())).isEmpty();
    }

    private byte[] config(String id) {
        return jdbc.queryForObject("SELECT config FROM games WHERE id = ?", byte[].class, id);
    }

    private JsonNode body(HttpResponse<String> response) { return json.readTree(response.body()); }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        var error = body(response);
        assertThat(error.path("code").asText()).isEqualTo(code);
        assertThat(error.path("issues").isArray()).isTrue();
        assertThat(error.has("registration")).isFalse();
        assertThat(error.has("message")).isTrue();
    }

    private Browser login(boolean confirmed) throws Exception {
        String username = "game_" + UUID.randomUUID().toString().substring(0, 8);
        var account = Account.pending(username, passwords.encode(PASSWORD), username + "@example.test");
        if (confirmed) account = account.confirmEmail();
        accounts.save(account);
        var browser = browser(username);
        assertThat(browser.post("/auth/login", "username=" + username + "&password=correct+horse+battery", true)
            .statusCode()).isEqualTo(204);
        return browser;
    }

    private Browser browser(String username) throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var browser = new Browser(username, HttpClient.newBuilder().cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER).build(), cookies, "http://localhost:" + port);
        browser.get("/auth/me");
        return browser;
    }

    private record Browser(String username, HttpClient client, CookieManager cookies, String origin) {
        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String content, boolean csrf) throws Exception {
            var request = HttpRequest.newBuilder(uri(path)).header("Content-Type",
                path.equals("/auth/login") ? "application/x-www-form-urlencoded" : "application/json");
            if (csrf) {
                String token = cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals("XSRF-TOKEN")).findFirst().orElseThrow().getValue();
                request.header("X-XSRF-TOKEN", token);
            }
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(content)).build(), HttpResponse.BodyHandlers.ofString());
        }

        private URI uri(String path) { return URI.create(origin + path); }
    }

}
