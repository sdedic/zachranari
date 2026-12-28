package com.firefighters.game.rest;

import com.firefighters.core.DataFieldMessage;
import com.firefighters.game.GameError;
import com.firefighters.game.GameException;
import com.firefighters.game.GameFilter;
import com.firefighters.game.GamePhase;
import com.firefighters.game.GameService;
import com.firefighters.game.GameSummary;
import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Adapts game creation and authorized overview reads to confirmed-account HTTP resources. */
@RestController
@RequestMapping(value = "/games", produces = "application/json")
@ApiResponses({
    @ApiResponse(responseCode = "401", ref = "#/components/responses/AuthenticationRequired"),
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
})
public class GameController {
    /** Listing sort fields, named after the flat summary properties exposed over HTTP. */
    @Schema(name = "GameSortField", enumAsRef = true)
    public enum SortField {
        id, ownerId, phase, createdAt, updatedAt, name, players, humans,
        aiCount, aiPolicy, firefighters, mode, difficulty, randomRoles, available
    }

    /** Canonical HTTP ordering directions; request parsing also accepts uppercase equivalents. */
    @Schema(name = "SortDirection", enumAsRef = true)
    public enum SortDirection { asc, desc }

    private final GameService games;

    /** Uses the public game-management contract. */
    public GameController(GameService games) { this.games = games; }

    /** Creates with HTTP 201 and Location; invalid settings return 400, active ownership 409. */
    @PostMapping
    @Operation(summary = "Create a private game setup", description = "An empty body uses defaults. With a body, null/blank name uses the default and null difficulty uses the mode default. "
        + "Ownership and initial human occupancy come from the server; a supplied humans value is ignored.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Created private setup", useReturnTypeSchema = true,
            headers = @Header(name = "Location", required = true, description = "Relative game summary resource; GET this URI",
                schema = @Schema(type = "string", format = "uri-reference"))),
        @ApiResponse(responseCode = "400", description = "Correct game.invalidSettings field issues, or game.invalidInput for malformed JSON, before resubmitting", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class))),
        @ApiResponse(responseCode = "409", description = "game.activeOwnership: continue with the existing GameSummary in data instead of creating another active game", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    })
    public ResponseEntity<GameSummary> create(Authentication authentication, @RequestBody(required = false) GameSettings settings) {
        var game = games.create(authentication.getName(), settings);
        return ResponseEntity.created(location(game.id())).body(game);
    }

    /** Returns HTTP 303 with the active owned resource Location, or 404 when none exists. */
    @GetMapping("/current")
    @Operation(summary = "Locate the caller's active game without creating one",
        description = "Follow Location with GET to read the summary. No response body or state change.")
    @ApiResponses({
        @ApiResponse(responseCode = "303", description = "Active owned game", content = @Content,
            headers = @Header(name = "Location", required = true, description = "Relative game summary resource; GET this URI",
                schema = @Schema(type = "string", format = "uri-reference"))),
        @ApiResponse(responseCode = "404", description = "game.noActiveGame: no active owned game exists; POST /games to create one", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    })
    public ResponseEntity<Void> current(Authentication authentication) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(location(games.current(authentication.getName()).id())).build();
    }

    /** Returns HTTP 200 for owner or post-advertisement summaries, 403 for inaccessible games, or 404 if missing. */
    @GetMapping("/{id}")
    @Operation(summary = "Read an owned or post-advertisement game summary")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Flat game summary", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", description = "game.notFound: the requested game does not exist", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    })
    public GameSummary summary(Authentication authentication, @PathVariable String id) {
        return games.summary(authentication.getName(), id);
    }

    /** Returns HTTP 200 with a visible summary page, or 400 for invalid filters, paging, or sorting. */
    @GetMapping
    @Operation(summary = "List visible game summaries",
        description = "Advertised, running, terminated, and abandoned games, plus the caller's own private setup. Filters combine with AND. "
            + "Offset is the zero-based first result index; size is 1–100. Sort is a flat summary field (default createdAt); "
            + "direction is asc or desc (default desc); ties use ascending ID. Phase uses lowercase names. "
            + "Name is a case-insensitive literal substring; minAvailable is inclusive.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Filtered summary page and matching totals", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "400", description = "game.invalidInput: correct the parameter named by a required, typeMismatch, or invalidValue field issue", content = @Content(mediaType = "application/json", schema = @Schema(implementation = GameFailureResponse.class)))
    })
    public GamePage list(Authentication authentication,
            @Parameter(schema = @Schema(type = "integer", format = "int64", minimum = "0", defaultValue = "0")) @RequestParam(defaultValue = "0") long offset,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "20")) @RequestParam(defaultValue = "20") int size,
            @Parameter(schema = @Schema(implementation = SortField.class, defaultValue = "createdAt"))
            @RequestParam(defaultValue = "createdAt") String sort,
            @Parameter(schema = @Schema(implementation = SortDirection.class, defaultValue = "desc"))
            @RequestParam(defaultValue = "desc") String direction,
            @Parameter(schema = @Schema(implementation = GamePhase.class))
            @RequestParam(required = false) String phase, @RequestParam(required = false) String ownerId,
            @RequestParam(required = false) GameMode mode, @RequestParam(required = false) Difficulty difficulty,
            @RequestParam(required = false) String name,
            @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0")) @RequestParam(required = false) Integer minAvailable) {
        Sort.Direction selectedDirection;
        if (direction.equalsIgnoreCase("asc")) selectedDirection = Sort.Direction.ASC;
        else if (direction.equalsIgnoreCase("desc")) selectedDirection = Sort.Direction.DESC;
        else throw invalidQuery("direction");
        GamePhase selectedPhase = null;
        if (phase != null) {
            for (var candidate : GamePhase.values()) {
                if (candidate.value().equals(phase)) selectedPhase = candidate;
            }
            if (selectedPhase == null) throw invalidQuery("phase");
        }
        var filter = new GameFilter(selectedPhase, ownerId, mode, difficulty, name, minAvailable);
        return new GamePage(games.list(authentication.getName(), filter,
            offset, size, Sort.by(selectedDirection, sort)), offset, size);
    }

    private static GameException invalidQuery(String field) {
        return new GameException(GameException.Reason.INVALID_INPUT,
            new GameError("game.invalidInput", "Invalid query parameter.",
                List.of(new DataFieldMessage("invalidValue", field))));
    }

    private static URI location(String id) { return URI.create("/games/" + id); }
}
