package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.controller.*;
import com.nitnk.FeFlagAndReConfig.dto.request.FeatureFlagUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.RemoteConfigUpdateRequest;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import com.nitnk.FeFlagAndReConfig.repository.RemoteConfigRepository;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class Phase3ApiAndLogicTests {

    @Mock private FeatureFlagRepository featureFlagRepository;
    @Mock private RemoteConfigRepository remoteConfigRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private FeatureFlagService featureFlagService;
    @Mock private RemoteConfigService remoteConfigService;
    @Mock private ApiKeyService apiKeyService;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserDetailsService userDetailsService;
    @Mock private UserService userService;
    @Mock private ProjectService projectService;
    @Mock private OrganizationService organizationService;
    @Mock private JwtUtil jwtUtil;

    private MockMvc buildMvc(Object controller) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void signupDtoValidation_returns400WithFieldErrors() throws Exception {
        UserController controller = new UserController(
                authenticationManager, userDetailsService, userService, projectService, organizationService, jwtUtil);
        MockMvc mvc = buildMvc(controller);

        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "username": "ab",
                                  "email": "not-an-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void malformedJsonBody_returns400StructuredError() throws Exception {
        FeatureFlagController controller = new FeatureFlagController(featureFlagService, authorizationService);
        MockMvc mvc = buildMvc(controller);

        mvc.perform(post("/api/projects/proj-1/flags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ malformed json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request or invalid field value"));
    }

    @Test
    void apiKeyList_masksSensitiveKey_andCreationReturnsKeyOnce() throws Exception {
        ApiKeyController controller = new ApiKeyController(apiKeyService, authorizationService);
        MockMvc mvc = buildMvc(controller);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setId("key-1");
        entity.setName("Prod SDK");
        entity.setKeyHash("hashed-value-never-exposed");
        entity.setKeyPrefix("ff_prod_abcd");
        entity.setProjectId("proj-1");
        entity.setEnvironment(Environment.PRODUCTION);
        entity.setType("client");
        entity.setCreatedBy("alice");
        entity.setCreatedAt(LocalDateTime.now());

        when(apiKeyService.getApiKeysByProjectId(eq("proj-1"), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(entity)));
        when(apiKeyService.createApiKey(eq("Prod SDK"), eq("proj-1"), eq(Environment.PRODUCTION), eq("client"), any()))
                .thenReturn(new ApiKeyService.CreatedApiKey(entity, "ff_prod_abcd_superSecretRawApiKey"));

        mvc.perform(get("/api/projects/proj-1/api-keys"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].key").doesNotExist())
                .andExpect(jsonPath("$.content[0].keyHash").doesNotExist())
                .andExpect(jsonPath("$.content[0].keyPreview").value("ff_prod_abcd****"));

        mvc.perform(post("/api/projects/proj-1/api-keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Prod SDK",
                                  "environment": "production",
                                  "type": "client"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("ff_prod_abcd_superSecretRawApiKey"))
                .andExpect(jsonPath("$.keyPreview").value("ff_prod_abcd****"))
                .andExpect(jsonPath("$.notice").exists());
    }

    @Test
    void featureFlagUpdate_preservesOmittedFieldsAndCreationMetadata() {
        FeatureFlagService service = new FeatureFlagService(featureFlagRepository, auditLogService);

        LocalDateTime createdAt = LocalDateTime.of(2025, 2, 1, 9, 30);
        EnvironmentConfig prodEnv = new EnvironmentConfig(Environment.PRODUCTION, true, 50, null, null, 12);
        FeatureFlagEntity existing = new FeatureFlagEntity(
                "flag-1", "dark-mode", "Dark Mode", "Old desc", FlagType.BOOLEAN,
                null, List.of("ui"), "proj-1", List.of(prodEnv), 99L,
                "creator", "creator", createdAt, createdAt
        );

        when(featureFlagRepository.findByKeyAndProjectId("dark-mode", "proj-1")).thenReturn(existing);
        when(featureFlagRepository.save(any(FeatureFlagEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        FeatureFlagUpdateRequest partialUpdate = new FeatureFlagUpdateRequest();
        partialUpdate.setDescription("New desc");

        FeatureFlagEntity updated = service.updateFeatureFlag("dark-mode", "proj-1", partialUpdate, "editor");

        assertEquals("flag-1", updated.getId());
        assertEquals("dark-mode", updated.getKey());
        assertEquals("proj-1", updated.getProjectId());
        assertEquals("Dark Mode", updated.getName());
        assertEquals("New desc", updated.getDescription());
        assertEquals(FlagType.BOOLEAN, updated.getType());
        assertEquals(List.of("ui"), updated.getTags());
        assertEquals(1, updated.getEnvironments().size());
        assertEquals(99L, updated.getEvaluations());
        assertEquals("creator", updated.getCreatedBy());
        assertEquals(createdAt, updated.getCreatedAt());
        assertEquals("editor", updated.getUpdatedBy());
    }

    @Test
    void remoteConfigUpdate_preservesOmittedFieldsAndCreationMetadata() {
        RemoteConfigService service = new RemoteConfigService(remoteConfigRepository, auditLogService);

        LocalDateTime createdAt = LocalDateTime.of(2025, 3, 10, 12, 0);
        EnvValue prodVal = new EnvValue(Environment.PRODUCTION, "5000");
        RemoteConfigEntity existing = new RemoteConfigEntity(
                "cfg-1", "timeout_ms", "Old desc", ConfigValueType.NUMBER,
                "proj-1", List.of(prodVal), "creator", "creator", createdAt, createdAt
        );

        when(remoteConfigRepository.findByKeyAndProjectId("timeout_ms", "proj-1")).thenReturn(existing);
        when(remoteConfigRepository.save(any(RemoteConfigEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        RemoteConfigUpdateRequest partialUpdate = new RemoteConfigUpdateRequest();
        partialUpdate.setDescription("Updated timeout");

        RemoteConfigEntity updated = service.updateRemoteConfig("timeout_ms", "proj-1", partialUpdate, "editor");

        assertEquals("cfg-1", updated.getId());
        assertEquals("timeout_ms", updated.getKey());
        assertEquals("proj-1", updated.getProjectId());
        assertEquals("Updated timeout", updated.getDescription());
        assertEquals(ConfigValueType.NUMBER, updated.getValueType());
        assertEquals(1, updated.getEnvironments().size());
        assertEquals("creator", updated.getCreatedBy());
        assertEquals(createdAt, updated.getCreatedAt());
        assertEquals("editor", updated.getUpdatedBy());
    }

    @Test
    void httpStatusCodesAndSanitizedErrors_401_403_404_409_500() throws Exception {
        UserController userController = new UserController(
                authenticationManager, userDetailsService, userService, projectService, organizationService, jwtUtil);
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));
        MockMvc userMvc = buildMvc(userController);

        userMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        FeatureFlagController flagController = new FeatureFlagController(featureFlagService, authorizationService);
        MockMvc flagMvc = buildMvc(flagController);

        when(authorizationService.verifyProjectAccess("other-proj"))
                .thenThrow(new AccessDeniedException("Access denied: you do not have access to this project"));
        flagMvc.perform(get("/api/projects/other-proj/flags"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        when(authorizationService.verifyProjectAccess("proj-1")).thenReturn(new ProjectEntity());
        when(featureFlagService.getFlagByKeyAndProject("missing", "proj-1")).thenReturn(null);
        flagMvc.perform(get("/api/projects/proj-1/flags/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(featureFlagService.createFeatureFlag(any(), any()))
                .thenThrow(new DuplicateResourceException("Feature flag already exists"));
        flagMvc.perform(post("/api/projects/proj-1/flags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"dup\",\"name\":\"Dup\",\"type\":\"boolean\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        when(featureFlagService.getAllByProjectId(eq("proj-1"), any(org.springframework.data.domain.Pageable.class)))
                .thenThrow(new RuntimeException("INTERNAL_DB_CONNECTION_STRING_LEAK"));
        flagMvc.perform(get("/api/projects/proj-1/flags"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message", not(containsString("INTERNAL_DB_CONNECTION_STRING_LEAK"))));
    }
}
