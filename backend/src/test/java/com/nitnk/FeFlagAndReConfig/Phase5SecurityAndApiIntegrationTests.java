package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.config.CorsConfig;
import com.nitnk.FeFlagAndReConfig.config.SpringSecurity;
import com.nitnk.FeFlagAndReConfig.controller.*;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.filter.JwtFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full Spring Security filter chain + MockMvc web-layer integration tests.
 * Uses the real SecurityFilterChain, JwtFilter, ApiKeyFilter, JwtUtil, PasswordEncoder,
 * AuthorizationService, Controllers, Services, and GlobalExceptionHandler.
 * Only the MongoDB repository layer and RedisTemplate are backed by in-memory stubs here;
 * real MongoDB + Redis connectivity and index creation are verified in LiveMongoRedisIntegrationTests.
 */
@WebMvcTest(controllers = {
        UserController.class,
        ProjectController.class,
        FeatureFlagController.class,
        RemoteConfigController.class,
        ApiKeyController.class,
        AuditLogController.class,
        DashboardController.class,
        SdkController.class
})
@Import({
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
class Phase5SecurityAndApiIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtil jwtUtil;

    @Value("${secret.key}")
    private String jwtSecret;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private OrganizationRepository organizationRepository;
    @MockitoBean private ProjectRepository projectRepository;
    @MockitoBean private FeatureFlagRepository featureFlagRepository;
    @MockitoBean private RemoteConfigRepository remoteConfigRepository;
    @MockitoBean private ApiKeyRepository apiKeyRepository;
    @MockitoBean private AuditLogRepository auditLogRepository;
    @MockitoBean private RedisTemplate<String, String> redisTemplate;

    private final Map<String, UserEntity> users = new ConcurrentHashMap<>();
    private final Map<String, OrganizationEntity> orgs = new ConcurrentHashMap<>();
    private final Map<String, ProjectEntity> projects = new ConcurrentHashMap<>();
    private final Map<String, FeatureFlagEntity> flags = new ConcurrentHashMap<>();
    private final Map<String, RemoteConfigEntity> configs = new ConcurrentHashMap<>();
    private final Map<String, ApiKeyEntity> apiKeys = new ConcurrentHashMap<>();
    private final Map<String, String> redisStore = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUpInMemoryRepositoryBehavior() {
        users.clear();
        orgs.clear();
        projects.clear();
        flags.clear();
        configs.clear();
        apiKeys.clear();
        redisStore.clear();

        // Users
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID().toString());
            users.put(u.getId(), u);
            return u;
        });
        when(userRepository.findByUsername(anyString())).thenAnswer(inv -> {
            String un = inv.getArgument(0);
            return users.values().stream().filter(u -> un.equals(u.getUsername())).findFirst().orElse(null);
        });
        when(userRepository.existsByUsername(anyString())).thenAnswer(inv -> {
            String un = inv.getArgument(0);
            return users.values().stream().anyMatch(u -> un.equals(u.getUsername()));
        });
        when(userRepository.existsByEmail(anyString())).thenAnswer(inv -> {
            String em = inv.getArgument(0);
            return users.values().stream().anyMatch(u -> em.equals(u.getEmail()));
        });

        // Organizations
        when(organizationRepository.save(any(OrganizationEntity.class))).thenAnswer(inv -> {
            OrganizationEntity o = inv.getArgument(0);
            if (o.getId() == null) o.setId(UUID.randomUUID().toString());
            orgs.put(o.getId(), o);
            return o;
        });
        when(organizationRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(orgs.get(inv.getArgument(0))));
        when(organizationRepository.findBySlug(anyString())).thenAnswer(inv -> {
            String slug = inv.getArgument(0);
            return orgs.values().stream().filter(o -> slug.equals(o.getSlug())).findFirst().orElse(null);
        });

        // Projects
        when(projectRepository.save(any(ProjectEntity.class))).thenAnswer(inv -> {
            ProjectEntity p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID().toString());
            projects.put(p.getId(), p);
            return p;
        });
        when(projectRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(projects.get(inv.getArgument(0))));
        when(projectRepository.findByOrgId(anyString())).thenAnswer(inv -> {
            String orgId = inv.getArgument(0);
            return projects.values().stream().filter(p -> orgId.equals(p.getOrgId())).toList();
        });
        when(projectRepository.findByOrgId(anyString(), any(org.springframework.data.domain.Pageable.class))).thenAnswer(inv -> {
            String orgId = inv.getArgument(0);
            var list = projects.values().stream().filter(p -> orgId.equals(p.getOrgId())).toList();
            return new org.springframework.data.domain.PageImpl<>(list, inv.getArgument(1), list.size());
        });
        when(projectRepository.existsByOrgIdAndSlug(anyString(), anyString())).thenAnswer(inv -> {
            String orgId = inv.getArgument(0);
            String slug = inv.getArgument(1);
            return projects.values().stream().anyMatch(p -> orgId.equals(p.getOrgId()) && slug.equals(p.getSlug()));
        });

        // Feature flags
        when(featureFlagRepository.save(any(FeatureFlagEntity.class))).thenAnswer(inv -> {
            FeatureFlagEntity f = inv.getArgument(0);
            if (f.getId() == null) f.setId(UUID.randomUUID().toString());
            flags.put(f.getId(), f);
            return f;
        });
        when(featureFlagRepository.findByProjectId(anyString())).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            return flags.values().stream().filter(f -> pid.equals(f.getProjectId())).toList();
        });
        when(featureFlagRepository.findByProjectId(anyString(), any(org.springframework.data.domain.Pageable.class))).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            var list = flags.values().stream().filter(f -> pid.equals(f.getProjectId())).toList();
            return new org.springframework.data.domain.PageImpl<>(list, inv.getArgument(1), list.size());
        });
        when(featureFlagRepository.findByKeyAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String pid = inv.getArgument(1);
            return flags.values().stream().filter(f -> key.equals(f.getKey()) && pid.equals(f.getProjectId())).findFirst().orElse(null);
        });
        when(featureFlagRepository.existsByKeyAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String pid = inv.getArgument(1);
            return flags.values().stream().anyMatch(f -> key.equals(f.getKey()) && pid.equals(f.getProjectId()));
        });
        when(featureFlagRepository.deleteByKeyAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String pid = inv.getArgument(1);
            long before = flags.size();
            flags.values().removeIf(f -> key.equals(f.getKey()) && pid.equals(f.getProjectId()));
            return before - flags.size();
        });

        // Remote configs
        when(remoteConfigRepository.save(any(RemoteConfigEntity.class))).thenAnswer(inv -> {
            RemoteConfigEntity c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID().toString());
            configs.put(c.getId(), c);
            return c;
        });
        when(remoteConfigRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(configs.get(inv.getArgument(0))));
        when(remoteConfigRepository.findByProjectId(anyString())).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            return configs.values().stream().filter(c -> pid.equals(c.getProjectId())).toList();
        });
        when(remoteConfigRepository.findByKeyAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String pid = inv.getArgument(1);
            return configs.values().stream().filter(c -> key.equals(c.getKey()) && pid.equals(c.getProjectId())).findFirst().orElse(null);
        });
        when(remoteConfigRepository.existsByKeyAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            String pid = inv.getArgument(1);
            return configs.values().stream().anyMatch(c -> key.equals(c.getKey()) && pid.equals(c.getProjectId()));
        });
        when(remoteConfigRepository.deleteByIdAndProjectId(anyString(), anyString())).thenAnswer(inv -> {
            String id = inv.getArgument(0);
            String pid = inv.getArgument(1);
            RemoteConfigEntity existing = configs.get(id);
            if (existing != null && pid.equals(existing.getProjectId())) {
                configs.remove(id);
                return 1L;
            }
            return 0L;
        });

        // API keys
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(inv -> {
            ApiKeyEntity k = inv.getArgument(0);
            if (k.getId() == null) k.setId(UUID.randomUUID().toString());
            apiKeys.put(k.getId(), k);
            return k;
        });
        when(apiKeyRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(apiKeys.get(inv.getArgument(0))));
        when(apiKeyRepository.findByProjectId(anyString())).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            return apiKeys.values().stream().filter(k -> pid.equals(k.getProjectId())).toList();
        });
        when(apiKeyRepository.findByKeyHash(anyString())).thenAnswer(inv -> {
            String hash = inv.getArgument(0);
            return apiKeys.values().stream().filter(k -> hash.equals(k.getKeyHash())).findFirst().orElse(null);
        });
        when(apiKeyRepository.findByKey(anyString())).thenAnswer(inv -> {
            String raw = inv.getArgument(0);
            return apiKeys.values().stream().filter(k -> raw.equals(k.getKey())).findFirst().orElse(null);
        });
        doAnswer(inv -> {
            apiKeys.remove((String) inv.getArgument(0));
            return null;
        }).when(apiKeyRepository).deleteById(anyString());

        // Audit logs
        when(auditLogRepository.save(any(AuditLogEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        // RedisTemplate
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenAnswer(inv -> redisStore.get((String) inv.getArgument(0)));
        doAnswer(inv -> {
            redisStore.put((String) inv.getArgument(0), (String) inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> redisStore.remove((String) inv.getArgument(0)) != null);
    }

    private JsonNode signupAndLogin(String name, String username, String email, String password) throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "username", username,
                                "email", email,
                                "password", password,
                                "role", "owner"
                        ))))
                .andExpect(status().isCreated());

        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(loginJson);
    }

    // ==================== STEP 3: AUTHENTICATION TESTS ====================

    @Test
    void authenticationLifecycle_signup_duplicate_login_jwtValidation() throws Exception {
        JsonNode auth = signupAndLogin("Alice", "alice@acme.com", "alice@acme.com", "StrongPass123!");
        String jwt = auth.get("token").asText();
        String projectId = auth.get("projectId").asText();
        assertNotNull(jwt);

        // Duplicate username -> 409
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice2","username":"alice@acme.com","email":"other@acme.com","password":"StrongPass123!"}
                                """))
                .andExpect(status().isConflict());

        // Duplicate email (case-insensitive) -> 409
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice3","username":"alice3","email":"ALICE@ACME.COM","password":"StrongPass123!"}
                                """))
                .andExpect(status().isConflict());

        // Invalid password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice@acme.com","password":"WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized());

        // Missing JWT -> 403 (Spring Security anonymous rejected)
        mockMvc.perform(get("/api/projects/" + projectId + "/flags"))
                .andExpect(status().isForbidden());

        // Malformed JWT -> 401
        mockMvc.perform(get("/api/projects/" + projectId + "/flags")
                        .header("Authorization", "Bearer malformed.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Expired JWT -> 401
        String expiredJwt = Jwts.builder()
                .subject("alice@acme.com")
                .issuedAt(new Date(System.currentTimeMillis() - 60_000))
                .expiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/projects/" + projectId + "/flags")
                        .header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("expired")));

        // Valid JWT -> 200
        mockMvc.perform(get("/api/projects/" + projectId + "/flags")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
    }

    // ==================== STEP 4: MULTI-TENANT SECURITY TESTS ====================

    @Test
    void multiTenantIsolation_userBCannotAccessOrModifyUserAResources() throws Exception {
        JsonNode userA = signupAndLogin("Alice", "alice@orgA.com", "alice@orgA.com", "StrongPass123!");
        JsonNode userB = signupAndLogin("Bob", "bob@orgB.com", "bob@orgB.com", "StrongPass123!");

        String jwtA = userA.get("token").asText();
        String orgA = userA.get("orgId").asText();
        String projA = userA.get("projectId").asText();

        String jwtB = userB.get("token").asText();
        String projB = userB.get("projectId").asText();

        // User A creates a flag, a remote config, and an API key
        mockMvc.perform(post("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"checkout-v2","name":"Checkout V2","type":"boolean"}
                                """))
                .andExpect(status().isCreated());

        String cfgJson = mockMvc.perform(post("/api/projects/" + projA + "/remote-configs")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"api_timeout","valueType":"number","description":"timeout"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String cfgAId = objectMapper.readTree(cfgJson).get("id").asText();

        String keyJson = mockMvc.perform(post("/api/projects/" + projA + "/api-keys")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Prod Key","environment":"production","type":"client"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String keyAId = objectMapper.readTree(keyJson).get("id").asText();

        // User A can access own org projects
        mockMvc.perform(get("/api/projects/org/" + orgA)
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isOk());

        // User B CANNOT access User A's org projects
        mockMvc.perform(get("/api/projects/org/" + orgA)
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());

        // User B CANNOT read or modify User A's flags
        mockMvc.perform(get("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/projects/" + projA + "/flags/checkout-v2")
                        .header("Authorization", "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"hacked\"}"))
                .andExpect(status().isForbidden());

        // User B CANNOT read or modify User A's remote configs
        mockMvc.perform(get("/api/projects/" + projA + "/remote-configs")
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());

        // User B CANNOT revoke User A's API key directly OR via User B's own projectId (cross-project deletion!)
        mockMvc.perform(delete("/api/projects/" + projA + "/api-keys/" + keyAId)
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/projects/" + projB + "/api-keys/" + keyAId)
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());

        // User B CANNOT delete User A's remote config via User B's projectId (cross-project deletion!)
        mockMvc.perform(delete("/api/projects/" + projB + "/remote-configs/" + cfgAId)
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
    }

    // ==================== STEP 5: FEATURE FLAG CRUD TESTS ====================

    @Test
    void featureFlagCrud_duplicateRejection_crossProjectSameKey_andMetadataPreservation() throws Exception {
        JsonNode userA = signupAndLogin("Alice", "alice@flags.com", "alice@flags.com", "StrongPass123!");
        JsonNode userB = signupAndLogin("Bob", "bob@flags.com", "bob@flags.com", "StrongPass123!");

        String jwtA = userA.get("token").asText();
        String projA = userA.get("projectId").asText();
        String jwtB = userB.get("token").asText();
        String projB = userB.get("projectId").asText();

        // Create
        String createdJson = mockMvc.perform(post("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "dark-mode",
                                  "name": "Dark Mode",
                                  "description": "Initial",
                                  "type": "boolean",
                                  "tags": ["ui"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("dark-mode"))
                .andReturn().getResponse().getContentAsString();
        String createdAt = objectMapper.readTree(createdJson).get("createdAt").asText();
        String createdBy = objectMapper.readTree(createdJson).get("createdBy").asText();

        // Duplicate in same project -> 409
        mockMvc.perform(post("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"dark-mode","name":"Dup","type":"boolean"}
                                """))
                .andExpect(status().isConflict());

        // Same key in different project -> 201
        mockMvc.perform(post("/api/projects/" + projB + "/flags")
                        .header("Authorization", "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"dark-mode","name":"Dark Mode B","type":"boolean"}
                                """))
                .andExpect(status().isCreated());

        // Read
        mockMvc.perform(get("/api/projects/" + projA + "/flags/dark-mode")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dark Mode"));

        // Partial PATCH preserves name, type, tags, createdAt, createdBy
        mockMvc.perform(patch("/api/projects/" + projA + "/flags/dark-mode")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"Patched description"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dark Mode"))
                .andExpect(jsonPath("$.description").value("Patched description"))
                .andExpect(jsonPath("$.tags[0]").value("ui"))
                .andExpect(jsonPath("$.createdBy").value(createdBy))
                .andExpect(jsonPath("$.createdAt").value(createdAt));

        // PUT update preserves createdAt/createdBy
        mockMvc.perform(put("/api/projects/" + projA + "/flags/dark-mode")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dark Mode V2"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dark Mode V2"))
                .andExpect(jsonPath("$.description").value("Patched description"))
                .andExpect(jsonPath("$.createdBy").value(createdBy))
                .andExpect(jsonPath("$.createdAt").value(createdAt));

        // Delete -> 204, then GET -> 404
        mockMvc.perform(delete("/api/projects/" + projA + "/flags/dark-mode")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/projects/" + projA + "/flags/dark-mode")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isNotFound());
    }

    // ==================== STEP 6: REMOTE CONFIG CRUD TESTS ====================

    @Test
    void remoteConfigCrud_duplicateRejection_crossProjectSameKey_andMetadataPreservation() throws Exception {
        JsonNode userA = signupAndLogin("Alice", "alice@cfg.com", "alice@cfg.com", "StrongPass123!");
        JsonNode userB = signupAndLogin("Bob", "bob@cfg.com", "bob@cfg.com", "StrongPass123!");

        String jwtA = userA.get("token").asText();
        String projA = userA.get("projectId").asText();
        String jwtB = userB.get("token").asText();
        String projB = userB.get("projectId").asText();

        // Create
        String createdJson = mockMvc.perform(post("/api/projects/" + projA + "/remote-configs")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"banner_text","description":"Initial","valueType":"string"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode createdNode = objectMapper.readTree(createdJson);
        String cfgId = createdNode.get("id").asText();
        String createdAt = createdNode.get("createdAt").asText();
        String createdBy = createdNode.get("createdBy").asText();

        // Duplicate in same project -> 409
        mockMvc.perform(post("/api/projects/" + projA + "/remote-configs")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"banner_text","valueType":"string"}
                                """))
                .andExpect(status().isConflict());

        // Same key in different project -> 201
        mockMvc.perform(post("/api/projects/" + projB + "/remote-configs")
                        .header("Authorization", "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"banner_text","valueType":"string"}
                                """))
                .andExpect(status().isCreated());

        // Partial PATCH preserves valueType, createdAt, createdBy
        mockMvc.perform(patch("/api/projects/" + projA + "/remote-configs/banner_text")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"Updated banner"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated banner"))
                .andExpect(jsonPath("$.valueType").value("string"))
                .andExpect(jsonPath("$.createdBy").value(createdBy))
                .andExpect(jsonPath("$.createdAt").value(createdAt));

        // Delete -> 204
        mockMvc.perform(delete("/api/projects/" + projA + "/remote-configs/" + cfgId)
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isNoContent());
    }

    // ==================== STEP 7: SDK API KEY & REDIS CACHE TESTS ====================

    @Test
    void sdkApiKey_readOnly_envScoping_managementBlocked_andCacheEvictionOnRevoke() throws Exception {
        JsonNode userA = signupAndLogin("Alice", "alice@sdk.com", "alice@sdk.com", "StrongPass123!");
        String jwtA = userA.get("token").asText();
        String projA = userA.get("projectId").asText();

        // Create flag with both DEVELOPMENT and PRODUCTION environments
        mockMvc.perform(post("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "new-search",
                                  "name": "New Search",
                                  "type": "boolean",
                                  "environments": [
                                    {"environment": "development", "enabled": true, "rolloutPercentage": 100},
                                    {"environment": "production", "enabled": false, "rolloutPercentage": 0}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        // Create PRODUCTION API key
        String keyJson = mockMvc.perform(post("/api/projects/" + projA + "/api-keys")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Prod SDK","environment":"production","type":"client"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String keyId = objectMapper.readTree(keyJson).get("id").asText();
        String rawApiKey = objectMapper.readTree(keyJson).get("key").asText();

        // Missing API key -> 401
        mockMvc.perform(get("/api/client/flags"))
                .andExpect(status().isUnauthorized());

        // Invalid API key -> 401
        mockMvc.perform(get("/api/client/flags")
                        .header("X-API-KEY", "invalid-key-123"))
                .andExpect(status().isUnauthorized());

        // Valid GET -> 200 and ONLY PRODUCTION environment returned (DEVELOPMENT filtered out)
        mockMvc.perform(get("/api/client/flags")
                        .header("X-API-KEY", rawApiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").value("new-search"))
                .andExpect(jsonPath("$[0].environments", hasSize(1)))
                .andExpect(jsonPath("$[0].environments[0].environment").value("production"));

        // Verify cached in Redis under hashed key (not raw key!); second call hits Redis without querying DB again
        String expectedCacheKey = ApiKeyService.cacheKey(com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator.hashApiKey(rawApiKey));
        assertTrue(redisStore.containsKey(expectedCacheKey));
        assertFalse(redisStore.get(expectedCacheKey).contains(rawApiKey));
        reset(apiKeyRepository);
        mockMvc.perform(head("/api/client/flags")
                        .header("X-API-KEY", rawApiKey))
                .andExpect(status().isOk());
        verify(apiKeyRepository, never()).findByKeyHash(anyString());
        verify(apiKeyRepository, never()).findByKey(anyString());

        // Write methods rejected with 403
        mockMvc.perform(post("/api/client/flags").header("X-API-KEY", rawApiKey))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/client/flags/new-search").header("X-API-KEY", rawApiKey))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/client/flags/new-search").header("X-API-KEY", rawApiKey))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/client/flags/new-search").header("X-API-KEY", rawApiKey))
                .andExpect(status().isForbidden());

        // SDK API key CANNOT access dashboard management endpoints (neither as X-API-KEY nor as Bearer)
        mockMvc.perform(get("/api/projects/" + projA + "/flags")
                        .header("X-API-KEY", rawApiKey))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + rawApiKey))
                .andExpect(status().isUnauthorized());

        // Re-stub repository for revocation, then revoke API key -> evicts Redis cache
        when(apiKeyRepository.findById(keyId)).thenReturn(Optional.ofNullable(apiKeys.get(keyId)));
        doAnswer(inv -> { apiKeys.remove((String) inv.getArgument(0)); return null; })
                .when(apiKeyRepository).deleteById(keyId);
        when(apiKeyRepository.findByKeyHash(anyString())).thenReturn(null);
        when(apiKeyRepository.findByKey(anyString())).thenReturn(null);

        mockMvc.perform(delete("/api/projects/" + projA + "/api-keys/" + keyId)
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isNoContent());

        assertFalse(redisStore.containsKey(expectedCacheKey));

        // Revoked key now rejected -> 401
        mockMvc.perform(get("/api/client/flags")
                        .header("X-API-KEY", rawApiKey))
                .andExpect(status().isUnauthorized());
    }

    // ==================== STEP 8: ERROR & VALIDATION TESTS ====================

    @Test
    void validationAndErrorSanitization_throughFullFilterChain() throws Exception {
        JsonNode userA = signupAndLogin("Alice", "alice@err.com", "alice@err.com", "StrongPass123!");
        String jwtA = userA.get("token").asText();
        String projA = userA.get("projectId").asText();

        // Missing required fields -> 400 + fieldErrors
        mockMvc.perform(post("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.key").exists())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.type").exists());

        // Non-existent project -> 404
        mockMvc.perform(get("/api/projects/non-existent-id/flags")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Unexpected 500 error does NOT expose internal exception details
        when(featureFlagRepository.findByProjectId(eq(projA), any(org.springframework.data.domain.Pageable.class)))
                .thenThrow(new RuntimeException("SENSITIVE_MONGO_URI_PASSWORD"));
        mockMvc.perform(get("/api/projects/" + projA + "/flags")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message", not(containsString("SENSITIVE_MONGO_URI_PASSWORD"))));
    }
}
