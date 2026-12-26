package com.helpdesk.ai.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI 3 metadata for Swagger UI.
 *
 * <p>Interactive API docs are available at {@code /swagger-ui.html} and the raw
 * OpenAPI specification at {@code /v3/api-docs}.
 */
@Configuration
public class OpenApiConfig {

    /**
     * Defines the top-level OpenAPI information shown in Swagger UI.
     *
     * @return configured {@link OpenAPI} instance
     */
    @Bean
    public OpenAPI helpDeskOpenApi() {
        // Set the API title, version, and summary shown at the top of Swagger UI.
        return new OpenAPI()
                .info(new Info()
                        .title("HelpDesk AI API")
                        .version("v1")
                        .description("REST API for managing support tickets, ticket lifecycle transitions, audit history, and support agents."));
    }
}
