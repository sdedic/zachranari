package com.firefighters.api;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GamePreviewController {
    @GetMapping("/public/games/preview")
    @Operation(summary = "List public game teasers without requiring a login")
    public List<GamePreview> preview() {
        // Populate with public fields from the game catalogue when games are available.
        return List.of();
    }

    public record GamePreview(String id, String title, String description) {}
}
