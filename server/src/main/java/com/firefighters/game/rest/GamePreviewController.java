package com.firefighters.game.rest;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import com.firefighters.game.GamePreview;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public game-preview endpoint returning {@link GamePreview} summaries; currently an empty catalogue.
 */
@RestController
public class GamePreviewController {
    /**
     * Returns HTTP 200 without authentication; the catalogue is currently a stub.
     * @return an empty list until public game teasers are implemented
     */
    @ApiResponse(responseCode = "200", description = "Public game previews", useReturnTypeSchema = true)
    @GetMapping("/public/games/preview")
    @Operation(summary = "List public game teasers without requiring a login")
    public List<GamePreview> preview() {
        // Populate with public fields from the game catalogue when games are available.
        return List.of();
    }
}
