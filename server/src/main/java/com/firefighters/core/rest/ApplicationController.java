package com.firefighters.core.rest;

import com.firefighters.core.ApplicationInfo;
import com.firefighters.core.Constants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public application identity endpoint returning {@link ApplicationInfo}.
 */
@RestController
@RequestMapping("/public")
@Tag(name = "Application", description = "Application identity and availability")
public class ApplicationController {
    /**
     * Returns public application metadata with HTTP 200; no login is required.
     * @return application name, availability, and version; this is not a dependency health probe
     */
    @GetMapping("/info")
    @Operation(summary = "Get application information", description = "Identifies the backend and confirms that it can serve API requests.")
    @ApiResponse(responseCode = "200", description = "Application information returned successfully")
    public ApplicationInfo info() {
        return new ApplicationInfo("Firefighters", "ready", Constants.APPLICATION_VERSION);
    }
}
