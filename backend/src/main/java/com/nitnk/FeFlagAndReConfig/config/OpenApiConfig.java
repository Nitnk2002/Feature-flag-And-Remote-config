package com.nitnk.FeFlagAndReConfig.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";
    public static final String API_KEY_AUTH_SCHEME = "apiKeyAuth";

    @Bean
    public OpenAPI flagFlowOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FlagFlow — Feature Flag & Remote Config API")
                        .version("1.0.0")
                        .description("""
                                Multi-tenant Feature Flag and Remote Configuration backend.

                                ### Authentication Schemes
                                - **Dashboard / Management APIs (`/api/projects/**`)**: Bearer JWT (`Authorization: Bearer <JWT_TOKEN>`) obtained via `POST /api/auth/login`. Enforces organization and project ownership.
                                - **SDK / Client APIs (`/api/client/**`)**: Scoped read-only API Key (`X-API-KEY: <YOUR_API_KEY>`). Keys are hashed with SHA-256 at rest, scoped to a single project and environment, and rate-limited (default 120 requests / 60s).

                                ### Pagination
                                Management list endpoints return `PageResponse<T>` with default `page=0`, `size=20`, max `size=100`, and stable sorting.
                                """)
                        .contact(new Contact()
                                .name("FlagFlow Backend")
                                .url("https://github.com/Nitnk2002/Feature-flag-And-Remote-config")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .name(BEARER_AUTH_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT obtained from POST /api/auth/login. Pass as: Authorization: Bearer <JWT_TOKEN>"))
                        .addSecuritySchemes(API_KEY_AUTH_SCHEME, new SecurityScheme()
                                .name("X-API-KEY")
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .description("Project- and environment-scoped SDK API key generated from POST /api/projects/{projectId}/api-keys. Raw key is shown only once at creation or rotation.")));
    }
}
