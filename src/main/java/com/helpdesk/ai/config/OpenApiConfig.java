package com.helpdesk.ai.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI 3 metadata and Bearer JWT authentication for Swagger UI.
 *
 * <p>Interactive API docs are available at {@code /swagger-ui.html} and the raw
 * OpenAPI specification at {@code /v3/api-docs}.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    /**
     * Defines the top-level OpenAPI information and JWT bearer security scheme shown in Swagger UI.
     *
     * @return configured {@link OpenAPI} instance
     */
    @Bean
    public OpenAPI helpDeskOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("HelpDesk AI API")
                        .version("v1")
                        .description("REST API for managing support tickets, ticket lifecycle transitions, audit history, customers, and support agents."))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
