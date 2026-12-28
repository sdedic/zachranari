package com.firefighters.core.spring;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Schema;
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
        description = "REST API for the Firefighters browser game: accounts, login state, protected game creation/discovery/configuration, and public game previews. GET /auth/me initializes the XSRF-TOKEN cookie. Copy its current value into the X-XSRF-TOKEN header for mutations."),
    servers = @Server(url = "/", description = "Current server")
)
public class OpenApiConfiguration {
    /**
     * Registers reusable security and account-error responses referenced by controller annotations.
     * @return API components with unspecified security-error bodies and the existing account-error contract
     */
    @Bean
    OpenAPI sharedResponses() {
        return new OpenAPI().components(new Components()
            .addResponses("AuthenticationRequired", new ApiResponse().description("Sign in required")
                .content(new Content().addMediaType("*/*", new MediaType())))
            .addResponses("Forbidden", new ApiResponse()
                .description("Access denied by role or ownership checks, or missing/invalid CSRF token on mutations")
                .content(new Content().addMediaType("*/*", new MediaType())))
            .addResponses("AccountNotFound", new ApiResponse().description("Account not found")
                .content(new Content().addMediaType("application/json",
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError")))))
            .addResponses("ConfirmationCooldown", new ApiResponse().description("Confirmation resend cooldown is active")
                .addHeaderObject("Retry-After", new Header()
                    .description("Seconds until another code can be requested; present when cooldown metadata is available")
                    .schema(new IntegerSchema()))
                .content(new Content().addMediaType("application/json",
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError"))))));
    }

    /** Preserves nullable enum uses without making shared enum components nullable. */
    @Bean
    OpenApiCustomizer nullableEnumChoices() {
        return api -> {
            for (Schema<?> schema : api.getComponents().getSchemas().values()) {
                if (schema.getProperties() == null) continue;
                for (Schema<?> property : schema.getProperties().values()) {
                    if (property.getTypes() == null || !property.getTypes().contains("null")) continue;
                    if (property.get$ref() != null) {
                        String reference = property.get$ref();
                        property.set$ref(null);
                        property.setTypes(null);
                        property.setType(null);
                        property.addAnyOfItem(new Schema<>().$ref(reference));
                        property.addAnyOfItem(new Schema<>().types(java.util.Set.of("null")));
                    } else if (property.getEnum() != null && !property.getEnum().contains(null)) {
                        property.getEnum().add(null);
                    }
                }
            }
        };
    }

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
