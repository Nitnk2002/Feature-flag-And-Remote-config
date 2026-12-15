package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.config.CorsConfig;
import com.nitnk.FeFlagAndReConfig.config.ProductionConfigValidator;
import com.nitnk.FeFlagAndReConfig.config.SpringSecurity;
import com.nitnk.FeFlagAndReConfig.controller.UserController;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.filter.JwtFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Phase9ProductionConfigTests {

    @Test
    void prodValidator_blocksMissingSecretsAndWildcardCors_andAcceptsValidProdConfig() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        String validSecret = "AValidProductionJwtSecretThatIsDefinitelyAtLeast32Bytes!";

        // Missing JWT secret
        assertThrows(IllegalStateException.class, () ->
                new ProductionConfigValidator(prodEnv, "", "mongodb://db/app", "redis://cache:6379", "https://app.example.com").validate());

        // Short JWT secret
        assertThrows(IllegalStateException.class, () ->
                new ProductionConfigValidator(prodEnv, "too-short", "mongodb://db/app", "redis://cache:6379", "https://app.example.com").validate());

        // Missing MongoDB URI
        assertThrows(IllegalStateException.class, () ->
                new ProductionConfigValidator(prodEnv, validSecret, "", "redis://cache:6379", "https://app.example.com").validate());

        // Missing Redis URI
        assertThrows(IllegalStateException.class, () ->
                new ProductionConfigValidator(prodEnv, validSecret, "mongodb://db/app", "", "https://app.example.com").validate());

        // Wildcard CORS forbidden
        assertThrows(IllegalStateException.class, () ->
                new ProductionConfigValidator(prodEnv, validSecret, "mongodb://db/app", "redis://cache:6379", "*").validate());

        // Valid prod configuration succeeds
        assertDoesNotThrow(() ->
                new ProductionConfigValidator(prodEnv, validSecret, "mongodb://db/app", "redis://cache:6379", "https://app.example.com").validate());

        // Dev profile does not trigger prod fail-fast check
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");
        assertDoesNotThrow(() ->
                new ProductionConfigValidator(devEnv, "", "", "", "").validate());
    }

    @Test
    void corsConfig_rejectsWildcardOrigin() {
        CorsConfig corsConfig = new CorsConfig();
        ReflectionTestUtils.setField(corsConfig, "allowedOrigins", "https://app.example.com, *");
        assertThrows(IllegalStateException.class, corsConfig::corsConfigurationSource);
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisService_redactsRawKeysAndHashesInLogHelper() {
        RedisService service = new RedisService(mock(RedisTemplate.class), new ObjectMapper());
        assertEquals("API-KEY-HASH:****", service.redactKey("API-KEY-HASH:abcdef1234567890"));
        assertEquals("API-KEY-****", service.redactKey("API-KEY-ff_prod_secretValue"));
        assertEquals("FLAG-CFG:proj-1:PRODUCTION:dark_mode", service.redactKey("FLAG-CFG:proj-1:PRODUCTION:dark_mode"));
    }

    @Test
    void globalExceptionHandler_sanitizesUnexpected500Errors() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var response = handler.handleGlobalException(
                new RuntimeException("mongodb://admin:supersecret@prod-host:27017"),
                new MockHttpServletRequest("GET", "/api/projects/p1/flags"));

        assertEquals(500, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().getMessage().contains("supersecret"));
        assertFalse(response.getBody().getMessage().contains("prod-host"));
    }

    @Nested
    @WebMvcTest(controllers = { UserController.class })
    @TestPropertySource(properties = {
            "app.swagger.enabled=false",
            "cors.allowed-origins=https://app.example.com"
    })
    @Import({
            SpringSecurity.class,
            CorsConfig.class,
            JwtFilter.class,
            ApiKeyFilter.class,
            JwtUtil.class,
            GlobalExceptionHandler.class,
            UserDetailsServiceImpl.class,
            UserService.class,
            OrganizationService.class,
            ProjectService.class,
            RedisService.class,
            RateLimitService.class
    })
    class ProductionSecurityHeadersAndSwaggerToggleTests {

        @Autowired private MockMvc mockMvc;

        @MockitoBean private UserRepository userRepository;
        @MockitoBean private OrganizationRepository organizationRepository;
        @MockitoBean private ProjectRepository projectRepository;
        @MockitoBean private ApiKeyRepository apiKeyRepository;
        @MockitoBean private RedisTemplate<String, String> redisTemplate;

        @Test
        void swaggerDisabledInProd_actuatorSensitiveEndpointsDenied_andSecurityHeadersPresent() throws Exception {
            // Swagger & OpenAPI docs denied when app.swagger.enabled=false
            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"));

            mockMvc.perform(get("/swagger-ui.html"))
                    .andExpect(status().isForbidden());

            // Non-health actuator endpoints denied
            mockMvc.perform(get("/actuator/env"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/actuator/beans"))
                    .andExpect(status().isForbidden());

            // Health probe path is permitted by Spring Security (404 only because Actuator MVC isn't loaded in @WebMvcTest slice)
            mockMvc.perform(get("/actuator/health/liveness"))
                    .andExpect(status().is(not(401)))
                    .andExpect(status().is(not(403)));
        }
    }
}
