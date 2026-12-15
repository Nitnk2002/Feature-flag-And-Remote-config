package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.config.CorsConfig;
import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.config.SpringSecurity;
import com.nitnk.FeFlagAndReConfig.controller.*;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.filter.JwtFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigParameters;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springdoc.webmvc.ui.SwaggerConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        UserController.class,
        ProjectController.class,
        FeatureFlagController.class,
        RemoteConfigController.class,
        ApiKeyController.class,
        AuditLogController.class,
        DashboardController.class,
        SdkController.class,
        OpenApiWebMvcResource.class
})
@Import({
        OpenApiConfig.class,
        SpringDocConfiguration.class,
        SpringDocConfigProperties.class,
        SpringDocWebMvcConfiguration.class,
        SwaggerConfig.class,
        SwaggerUiConfigProperties.class,
        SwaggerUiOAuthProperties.class,
        SwaggerUiConfigParameters.class,
        SpringSecurity.class,
        CorsConfig.class,
        JwtFilter.class,
        ApiKeyFilter.class,
        JwtUtil.class,
        GlobalExceptionHandler.class,
        UserDetailsServiceImpl.class,
        AuthorizationService.class,
        UserService.class,
        OrganizationService.class,
        ProjectService.class,
        FeatureFlagService.class,
        FlagEvaluationService.class,
        RemoteConfigService.class,
        ApiKeyService.class,
        AuditLogService.class,
        RedisService.class,
        RateLimitService.class,
        EvaluationAnalyticsService.class
})
class Phase9OpenApiDocumentationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private OpenAPI openAPI;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private OrganizationRepository organizationRepository;
    @MockitoBean private ProjectRepository projectRepository;
    @MockitoBean private FeatureFlagRepository featureFlagRepository;
    @MockitoBean private RemoteConfigRepository remoteConfigRepository;
    @MockitoBean private ApiKeyRepository apiKeyRepository;
    @MockitoBean private AuditLogRepository auditLogRepository;
    @MockitoBean private RedisTemplate<String, String> redisTemplate;

    @Test
    void openApiConfig_definesMetadataAndBothAuthSchemes() {
        assertNotNull(openAPI.getInfo());
        assertEquals("FlagFlow — Feature Flag & Remote Config API", openAPI.getInfo().getTitle());
        assertEquals("1.0.0", openAPI.getInfo().getVersion());

        SecurityScheme bearer = openAPI.getComponents().getSecuritySchemes().get(OpenApiConfig.BEARER_AUTH_SCHEME);
        assertNotNull(bearer);
        assertEquals(SecurityScheme.Type.HTTP, bearer.getType());
        assertEquals("bearer", bearer.getScheme());

        SecurityScheme apiKey = openAPI.getComponents().getSecuritySchemes().get(OpenApiConfig.API_KEY_AUTH_SCHEME);
        assertNotNull(apiKey);
        assertEquals(SecurityScheme.Type.APIKEY, apiKey.getType());
        assertEquals("X-API-KEY", apiKey.getName());
        assertEquals(SecurityScheme.In.HEADER, apiKey.getIn());
    }

    @Test
    void openApiJsonEndpoint_returnsAllDocumentedPathsAndAuthSchemes_withoutWeakeningApiSecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi", startsWith("3.")))
                .andExpect(jsonPath("$.info.title").value("FlagFlow — Feature Flag & Remote Config API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.apiKeyAuth.name").value("X-API-KEY"))
                .andExpect(jsonPath("$.paths['/api/auth/signup'].post").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
                .andExpect(jsonPath("$.paths['/api/projects/org/{orgId}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/flags'].get").exists())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/remote-configs'].get").exists())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/api-keys/{id}/rotate'].post").exists())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/audit-logs'].get").exists())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/dashboard/stats'].get").exists())
                .andExpect(jsonPath("$.paths['/api/client/flags/{flagKey}/evaluate'].post").exists())
                .andExpect(jsonPath("$.paths['/api/client/configs/{key}'].get").exists());

        // Swagger UI redirect is permitted
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        // Protected endpoints remain strictly protected
        mockMvc.perform(get("/api/projects/proj-1/flags"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/client/flags"))
                .andExpect(status().isUnauthorized());
    }
}
