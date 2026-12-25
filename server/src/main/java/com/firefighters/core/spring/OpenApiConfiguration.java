package com.firefighters.core.spring;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Describes the application API and adds login/logout operations handled outside MVC controllers.
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(title = "Firefighters API", version = "0.1.0",
        description = "REST API for the Firefighters browser game: accounts, login state and public game previews. GET /auth/me initializes the XSRF-TOKEN cookie. Copy its current value into the X-XSRF-TOKEN header for mutations."),
    servers = @Server(url = "/", description = "Current server")
)
public class OpenApiConfiguration {
    @Bean
    OpenApiCustomizer authenticationEndpoints() {
        // These endpoints are handled by security filters rather than MVC controllers.
        return api -> {
            var credentials = new ObjectSchema()
                .addProperty("username", new StringSchema())
                .addProperty("password", new StringSchema().format("password"))
                .required(java.util.List.of("username", "password"));
            var loginFailure = new ObjectSchema()
                .addProperty("message", new StringSchema())
                .addProperty("remainingAttempts", new IntegerSchema().minimum(java.math.BigDecimal.ZERO)
                    .types(new java.util.LinkedHashSet<>(java.util.List.of("integer", "null")))
                    .description("Remaining incorrect password attempts after this failure; null for an unknown account. Zero while locked."))
                .addProperty("lockoutUntil", new StringSchema().format("date-time")
                    .types(new java.util.LinkedHashSet<>(java.util.List.of("string", "null")))
                    .description("UTC time when the current lockout ends, or null when no lockout applies."))
                .required(java.util.List.of("message", "remainingAttempts", "lockoutUntil"));
            api.path("/auth/login", new PathItem().post(new Operation()
                .summary("Log in or resume email confirmation")
                .description("Copy the XSRF-TOKEN cookie into the X-XSRF-TOKEN header. Follow with GET /auth/me: confirmed accounts receive a persistent login; unconfirmed accounts receive only a restricted session with REGISTRATION_PENDING state. Fetch confirmation details separately from /users/{userid}/confirmations. Incorrect passwords count toward a configurable temporary lockout; all rejected logins return 401 with JSON message, remainingAttempts and lockoutUntil. Remaining attempts are counted after this failure, zero during lockout and null for unknown accounts. Exposing account-specific counters can disclose account existence. Password recovery remains available.")
                .requestBody(new RequestBody().required(true).content(new Content()
                    .addMediaType("application/x-www-form-urlencoded", new MediaType().schema(credentials))))
                .responses(new ApiResponses()
                    .addApiResponse("204", new ApiResponse().description("Password accepted; check /auth/me for full login or pending confirmation"))
                    .addApiResponse("401", new ApiResponse().description("Invalid credentials or temporary password lockout")
                        .content(new Content().addMediaType("application/json", new MediaType().schema(loginFailure))))
                    .addApiResponse("403", new ApiResponse().description("Invalid CSRF token")))));
            api.path("/auth/logout", new PathItem().post(new Operation()
                .summary("Log out and revoke remembered logins")
                .description("Copy the XSRF-TOKEN cookie into the X-XSRF-TOKEN header. Clears authentication and issues a fresh CSRF cookie for the next login.")
                .responses(new ApiResponses()
                    .addApiResponse("204", new ApiResponse().description("Logged out"))
                    .addApiResponse("403", new ApiResponse().description("Invalid CSRF token")))));
        };
    }
}
