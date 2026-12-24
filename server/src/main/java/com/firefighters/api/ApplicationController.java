package com.firefighters.api;

import com.firefighters.util.Constants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/public")
@Tag(name = "Application", description = "Application identity and availability")
public class ApplicationController {
    @GetMapping("/info")
    @Operation(summary = "Get application information", description = "Identifies the backend and confirms that it can serve API requests.")
    @ApiResponse(responseCode = "200", description = "Application information returned successfully")
    public ApplicationInfo info() {
        return new ApplicationInfo("Firefighters", "ready", Constants.APPLICATION_VERSION);
    }

    public record ApplicationInfo(
        @Schema(description = "Application name", example = "Firefighters") String name,
        @Schema(description = "API availability", example = "ready", allowableValues = {"ready"}) String status,
        @Schema(description = "Application version", example = "1.0.1", pattern = "[0-9.]+") String version
    ) {}
}
