package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nitnk.FeFlagAndReConfig.config.CorsConfig;
import com.nitnk.FeFlagAndReConfig.config.RedisConfig;
import com.nitnk.FeFlagAndReConfig.controller.SdkController;
import com.nitnk.FeFlagAndReConfig.dto.request.UserSignupRequest;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.filter.JwtFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class Phase1SecurityTests {

    @Mock private UserRepository userRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private RemoteConfigRepository remoteConfigRepository;
    @Mock private ApiKeyRepository apiKeyRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private RedisService redisService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OrganizationService organizationService;
    @Mock private ProjectService projectService;
    @Mock private FeatureFlagService featureFlagService;
    @Mock private RemoteConfigService remoteConfigService;
    @Mock private UserDetailsService userDetailsService;
    @Mock private FilterChain filterChain;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username, String role) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void verifyOrgAccess_allowsOwnOrg_andDeniesOtherOrg() {
        AuthorizationService authService = new AuthorizationService(userRepository, projectRepository);
        UserEntity user = new UserEntity();
        user.setUsername("alice@example.com");
        user.setOrgId("org-1");

        authenticateAs("alice@example.com", "VIEWER");
        when(userRepository.findByUsername("alice@example.com")).thenReturn(user);

        assertDoesNotThrow(() -> authService.verifyOrgAccess("org-1"));
        assertThrows(AccessDeniedException.class, () -> authService.verifyOrgAccess("org-2"));
    }

    @Test
    void verifyProjectAccess_allowsOwnOrgProject_deniesCrossOrg_throwsNotFound() {
        AuthorizationService authService = new AuthorizationService(userRepository, projectRepository);
        UserEntity user = new UserEntity();
        user.setUsername("alice@example.com");
        user.setOrgId("org-1");

        ProjectEntity ownProject = new ProjectEntity();
        ownProject.setId("proj-1");
        ownProject.setOrgId("org-1");

        ProjectEntity otherProject = new ProjectEntity();
        otherProject.setId("proj-2");
        otherProject.setOrgId("org-2");

        authenticateAs("alice@example.com", "VIEWER");
        when(userRepository.findByUsername("alice@example.com")).thenReturn(user);
        when(projectRepository.findById("proj-1")).thenReturn(Optional.of(ownProject));
        when(projectRepository.findById("proj-2")).thenReturn(Optional.of(otherProject));
        when(projectRepository.findById("proj-missing")).thenReturn(Optional.empty());

        assertEquals(ownProject, authService.verifyProjectAccess("proj-1"));
        assertThrows(AccessDeniedException.class, () -> authService.verifyProjectAccess("proj-2"));
        assertThrows(ResourceNotFoundException.class, () -> authService.verifyProjectAccess("proj-missing"));
    }

    @Test
    void deleteRemoteConfig_preventsCrossProjectDeletion() {
        RemoteConfigService service = new RemoteConfigService(remoteConfigRepository, auditLogService);

        RemoteConfigEntity config = new RemoteConfigEntity();
        config.setId("cfg-1");
        config.setProjectId("proj-1");
        when(remoteConfigRepository.findById("cfg-1")).thenReturn(Optional.of(config));

        assertThrows(AccessDeniedException.class, () -> service.deleteRemoteConfig("cfg-1", "proj-2"));
        verify(remoteConfigRepository, never()).deleteByIdAndProjectId(anyString(), anyString());

        assertDoesNotThrow(() -> service.deleteRemoteConfig("cfg-1", "proj-1"));
        verify(remoteConfigRepository).deleteByIdAndProjectId("cfg-1", "proj-1");
    }

    @Test
    void revokeApiKey_preventsCrossProjectRevocation_andEvictsCache() {
        ApiKeyService service = new ApiKeyService(apiKeyRepository, redisService);

        ApiKeyEntity key = new ApiKeyEntity();
        key.setId("key-1");
        key.setProjectId("proj-1");
        key.setKeyHash("hashed-secret-key");
        when(apiKeyRepository.findById("key-1")).thenReturn(Optional.of(key));

        assertThrows(AccessDeniedException.class, () -> service.revokeApiKey("key-1", "proj-2"));
        verify(apiKeyRepository, never()).deleteById(anyString());

        assertDoesNotThrow(() -> service.revokeApiKey("key-1", "proj-1"));
        verify(apiKeyRepository).deleteById("key-1");
        verify(redisService).delete("API-KEY-HASH:hashed-secret-key");
    }

    @Test
    void jwtFilter_rejectsApiKeyUsedAsBearerToken() throws Exception {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secretKey", "TestOnlySecretKeyForUnitTestsMustBeAtLeast32BytesLong!");

        JwtFilter jwtFilter = new JwtFilter(userDetailsService, jwtUtil);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/projects/proj-1/flags");
        request.addHeader("Authorization", "Bearer some-raw-sdk-api-key-not-a-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();

        jwtFilter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void apiKeyFilter_enforcesReadOnly_andScopesToProjectAndEnvironment() throws Exception {
        ApiKeyFilter apiKeyFilter = new ApiKeyFilter(apiKeyRepository, redisService);

        // 1. Write method rejected with 403
        MockHttpServletRequest postReq = new MockHttpServletRequest("POST", "/api/client/flags");
        postReq.addHeader("X-API-KEY", "valid-key");
        MockHttpServletResponse postRes = new MockHttpServletResponse();
        apiKeyFilter.doFilter(postReq, postRes, filterChain);
        assertEquals(403, postRes.getStatus());
        verify(filterChain, never()).doFilter(postReq, postRes);

        // 2. Valid GET request sets ROLE_SDK_CLIENT and scopes attributes
        String expectedHash = com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator.hashApiKey("valid-key");
        ApiKeyEntity keyEntity = new ApiKeyEntity();
        keyEntity.setId("key-1");
        keyEntity.setKeyHash(expectedHash);
        keyEntity.setProjectId("proj-1");
        keyEntity.setEnvironment(Environment.PRODUCTION);

        when(redisService.get("API-KEY-HASH:" + expectedHash, com.nitnk.FeFlagAndReConfig.dto.response.CachedApiKey.class)).thenReturn(null);
        when(apiKeyRepository.findByKeyHash(expectedHash)).thenReturn(keyEntity);

        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/client/flags");
        getReq.addHeader("X-API-KEY", "valid-key");
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        apiKeyFilter.doFilter(getReq, getRes, filterChain);

        assertEquals(200, getRes.getStatus());
        assertEquals("proj-1", getReq.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID));
        assertEquals(Environment.PRODUCTION, getReq.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertTrue(SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SDK_CLIENT")));
        verify(filterChain).doFilter(getReq, getRes);
    }

    @Test
    void sdkController_returnsOnlyApiKeyScopedEnvironment() {
        SdkController controller = new SdkController(featureFlagService, remoteConfigService);

        EnvironmentConfig devEnv = new EnvironmentConfig(Environment.DEVELOPMENT, true, 100, null, null, 0);
        EnvironmentConfig prodEnv = new EnvironmentConfig(Environment.PRODUCTION, false, 0, null, null, 0);
        FeatureFlagEntity flag = new FeatureFlagEntity();
        flag.setKey("dark-mode");
        flag.setProjectId("proj-1");
        flag.setEnvironments(List.of(devEnv, prodEnv));

        when(featureFlagService.getAllByProjectId("proj-1")).thenReturn(List.of(flag));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/client/flags");
        request.setAttribute(ApiKeyFilter.ATTR_PROJECT_ID, "proj-1");
        request.setAttribute(ApiKeyFilter.ATTR_ENVIRONMENT, Environment.PRODUCTION);

        var response = controller.getScopedFlags(request);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().size());
        assertEquals(1, response.getBody().get(0).getEnvironments().size());
        assertEquals(Environment.PRODUCTION, response.getBody().get(0).getEnvironments().get(0).getEnvironment());
    }

    @Test
    void signup_ignoresPrivilegedRole_andCreatesUniqueOrgPerUser() {
        UserService userService = new UserService(userRepository, passwordEncoder, organizationService, projectService);

        UserSignupRequest req = new UserSignupRequest();
        req.setName("John");
        req.setUsername("john@yahoo.com");
        req.setEmail("john@yahoo.com");
        req.setPassword("password123");
        req.setRole(UserRole.OWNER); // Attempted privilege escalation

        OrganizationEntity existingOrg = new OrganizationEntity();
        existingOrg.setId("org-existing");
        existingOrg.setSlug("john");

        OrganizationEntity newOrg = new OrganizationEntity();
        newOrg.setId("org-new");

        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        when(organizationService.getOrgBySlug("john")).thenReturn(existingOrg);
        when(organizationService.getOrgBySlug(argThat(s -> s != null && s.startsWith("john-")))).thenReturn(null);
        when(organizationService.createOrganization(anyString(), argThat(s -> s != null && s.startsWith("john-")), eq("hobby")))
                .thenReturn(newOrg);

        userService.saveEntry(req);

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertEquals(UserRole.VIEWER, captor.getValue().getRole());
        assertEquals("org-new", captor.getValue().getOrgId());
    }

    @Test
    void jwtUtil_requiresEnvSecret_andCorsDisallowsWildcard() {
        JwtUtil blankJwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(blankJwtUtil, "secretKey", "");
        assertThrows(IllegalStateException.class, () -> blankJwtUtil.generateToken("alice"));

        JwtUtil validJwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(validJwtUtil, "secretKey", "TestOnlySecretKeyForUnitTestsMustBeAtLeast32BytesLong!");
        String token = validJwtUtil.generateToken("alice");
        assertEquals("alice", validJwtUtil.extractUsername(token));
        assertTrue(validJwtUtil.validateToken(token));

        CorsConfig corsConfig = new CorsConfig();
        ReflectionTestUtils.setField(corsConfig, "allowedOrigins", "http://localhost:3000, https://app.example.com");
        CorsConfigurationSource source = corsConfig.corsConfigurationSource();
        CorsConfiguration cfg = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/projects"));
        assertNotNull(cfg);
        assertEquals(List.of("http://localhost:3000", "https://app.example.com"), cfg.getAllowedOrigins());
        assertNull(cfg.getAllowedOriginPatterns());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisConfigAndService_roundTripsApiKeyWithLocalDateTime() {
        RedisConnectionFactory connectionFactory = mock(RedisConnectionFactory.class);
        RedisTemplate<String, String> configuredTemplate = new RedisConfig().redisTemplate(connectionFactory);
        assertNotNull(configuredTemplate.getKeySerializer());
        assertNotNull(configuredTemplate.getValueSerializer());

        RedisTemplate<String, String> mockTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(mockTemplate.opsForValue()).thenReturn(valueOps);

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RedisService service = new RedisService(mockTemplate, mapper);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setId("key-1");
        entity.setName("Prod");
        entity.setKeyHash("hash-123");
        entity.setKeyPrefix("ff_prod_1234");
        entity.setProjectId("proj-1");
        entity.setEnvironment(Environment.PRODUCTION);
        entity.setType("client");
        entity.setCreatedBy("alice");
        entity.setCreatedAt(LocalDateTime.of(2025, 1, 1, 12, 0));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        service.set("API-KEY-raw-secret", entity, 3600L);
        verify(valueOps).set(eq("API-KEY-raw-secret"), jsonCaptor.capture(), eq(3600L), eq(TimeUnit.SECONDS));

        when(valueOps.get("API-KEY-raw-secret")).thenReturn(jsonCaptor.getValue());
        ApiKeyEntity cached = service.get("API-KEY-raw-secret", ApiKeyEntity.class);
        assertNotNull(cached);
        assertEquals("proj-1", cached.getProjectId());
        assertEquals(Environment.PRODUCTION, cached.getEnvironment());
    }

    @Test
    void jwtFilter_allowsPublicAuthEndpointsEvenWithExpiredBearerHeader() throws Exception {
        JwtUtil expiredJwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(expiredJwtUtil, "secretKey", "TestOnlySecretKeyForUnitTestsMustBeAtLeast32BytesLong!");
        ReflectionTestUtils.setField(expiredJwtUtil, "expirationMs", -60_000L);
        String expiredToken = expiredJwtUtil.generateToken("alice");

        JwtFilter filter = new JwtFilter(userDetailsService, expiredJwtUtil);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        req.addHeader("Authorization", "Bearer " + expiredToken);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertEquals(200, res.getStatus());
        verify(filterChain).doFilter(req, res);
    }
}
