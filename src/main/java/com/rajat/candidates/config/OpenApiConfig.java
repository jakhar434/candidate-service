package com.rajat.candidates.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * API documentation at /swagger-ui.html (the raw OpenAPI spec is at /v3/api-docs).
 * Declares HTTP Basic auth so Swagger UI shows an "Authorize" button.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Candidate Service API", version = "v1",
                description = "Create, view, update, delete, search and filter candidates"),
        security = @SecurityRequirement(name = "basicAuth"))
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic")
public class OpenApiConfig {
}
