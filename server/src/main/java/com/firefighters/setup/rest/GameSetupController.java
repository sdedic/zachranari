package com.firefighters.setup.rest;

import com.firefighters.setup.Difficulty;
import com.firefighters.setup.GameConfig;
import com.firefighters.setup.GameMode;
import com.firefighters.setup.GameSetup;
import com.firefighters.setup.GameSetupService;
import com.firefighters.setup.Specialist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Serves phase-authorized configuration and independent setup catalogs to confirmed accounts. */
@RestController
@RequestMapping(value = "/games", produces = "application/json")
@ApiResponses({
    @ApiResponse(responseCode = "401", ref = "#/components/responses/AuthenticationRequired"),
    @ApiResponse(responseCode = "403", ref = "#/components/responses/Forbidden")
})
public class GameSetupController {
    private final GameSetupService setups;

    /** Uses the public setup contract. */
    public GameSetupController(GameSetupService setups) { this.setups = setups; }

    /** Returns HTTP 200 with unresolved overrides and row version; private setup is owner-only (403 otherwise); missing games return 404. */
    @GetMapping("/{id}/setup")
    @Operation(summary = "Read full game configuration",
        description = "Owners can read any phase. Other confirmed users can read advertised, running, terminated, and abandoned games. Nullable options are saved overrides that inherit defaults, not resolved rules.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Versioned configuration with nullable overrides", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "404", description = "game.notFound: the requested game does not exist", content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/GameFailureResponse")))
    })
    public GameSetup setup(Authentication authentication, @PathVariable String id) {
        return setups.setup(authentication.getName(), id);
    }

    /** Returns HTTP 200 defaults; absent/invalid mode or invalid level returns 400. */
    @GetMapping("/options/defaults")
    @Operation(summary = "Read defaults for a mode and optional difficulty", description = "Omitted level uses the mode's configured default difficulty.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resolved configuration defaults", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "400", description = "game.invalidInput: supply mode and correct the query parameter named in issues", content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/GameFailureResponse")))
    })
    public GameConfig defaults(@RequestParam GameMode mode, @RequestParam(required = false) Difficulty level) {
        return setups.defaults(mode, level);
    }

    /** Returns HTTP 200 with ID-sorted metadata, independently of selected configuration. */
    @GetMapping("/options/specialists")
    @Operation(summary = "Read specialist numeric definitions")
    @ApiResponse(responseCode = "200", description = "ID-sorted specialist definitions", useReturnTypeSchema = true)
    public List<Specialist> specialists() { return setups.specialists(); }
}
