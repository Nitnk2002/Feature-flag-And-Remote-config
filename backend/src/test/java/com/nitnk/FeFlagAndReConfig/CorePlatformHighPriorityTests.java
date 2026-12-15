package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nitnk.FeFlagAndReConfig.controller.SdkController;
import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.BulkEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.EvaluationReason;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CorePlatformHighPriorityTests {

    @Mock private UserRepository userRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private TeamInvitationRepository invitationRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private FeatureFlagService featureFlagService;
    @Mock private RemoteConfigService remoteConfigService;
    @Mock private FlagEvaluationService flagEvaluationService;
    @Mock private EvaluationAnalyticsService evaluationAnalyticsService;
    @Mock private ResourceVersionRepository versionRepository;
    @Mock private RedisService redisService;

    @AfterEach
    void cleanupSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username, UserRole role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        username, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void rbac_enforcesEnvironmentPermissionsByRole() {
        AuthorizationService authService = new AuthorizationService(userRepository, projectRepository);

        UserEntity viewer = new UserEntity();
        viewer.setUsername("viewer@test.dev");
        viewer.setRole(UserRole.VIEWER);
        authenticateAs("viewer@test.dev", UserRole.VIEWER);
        when(userRepository.findByUsername("viewer@test.dev")).thenReturn(viewer);
        assertThrows(AccessDeniedException.class, () -> authService.requireEnvironmentWritePermission(Environment.DEVELOPMENT));

        UserEntity editor = new UserEntity();
        editor.setUsername("editor@test.dev");
        editor.setRole(UserRole.EDITOR);
        authenticateAs("editor@test.dev", UserRole.EDITOR);
        when(userRepository.findByUsername("editor@test.dev")).thenReturn(editor);
        assertDoesNotThrow(() -> authService.requireEnvironmentWritePermission(Environment.DEVELOPMENT));
        assertDoesNotThrow(() -> authService.requireEnvironmentWritePermission(Environment.STAGING));
        assertThrows(AccessDeniedException.class, () -> authService.requireEnvironmentWritePermission(Environment.PRODUCTION));

        UserEntity admin = new UserEntity();
        admin.setUsername("admin@test.dev");
        admin.setRole(UserRole.ADMIN);
        authenticateAs("admin@test.dev", UserRole.ADMIN);
        when(userRepository.findByUsername("admin@test.dev")).thenReturn(admin);
        assertDoesNotThrow(() -> authService.requireEnvironmentWritePermission(Environment.PRODUCTION));
        assertDoesNotThrow(authService::requireAdminOrOwner);
    }

    @Test
    void teamInvitations_createsHashedInviteAndAcceptsIntoOrganization() {
        TeamService teamService = new TeamService(
                userRepository, invitationRepository, organizationRepository, new BCryptPasswordEncoder());

        UserEntity owner = new UserEntity();
        owner.setId("u-owner");
        owner.setName("Owner");
        owner.setRole(UserRole.OWNER);
        owner.setOrgId("org-1");

        Map<String, TeamInvitationEntity> storedInvites = new HashMap<>();
        when(invitationRepository.existsByOrgIdAndEmailAndStatus("org-1", "alice@team.dev", "PENDING")).thenReturn(false);
        when(userRepository.findByEmail("alice@team.dev")).thenReturn(null);
        when(userRepository.findByUsername("alice@team.dev")).thenReturn(null);
        when(invitationRepository.save(any(TeamInvitationEntity.class))).thenAnswer(inv -> {
            TeamInvitationEntity e = inv.getArgument(0);
            if (e.getId() == null) e.setId("inv-1");
            storedInvites.put(e.getTokenHash(), e);
            return e;
        });

        Map<String, Object> inviteResult = teamService.inviteMember("org-1", "alice@team.dev", UserRole.EDITOR, owner);
        String rawToken = (String) inviteResult.get("inviteToken");
        assertNotNull(rawToken);
        assertFalse(storedInvites.containsKey(rawToken), "Invite token must be stored as SHA-256 hash");

        when(invitationRepository.findByTokenHash(anyString())).thenAnswer(inv -> storedInvites.get(inv.getArgument(0)));
        when(userRepository.existsByUsername("alice@team.dev")).thenReturn(false);
        when(userRepository.existsByEmail("alice@team.dev")).thenReturn(false);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(new OrganizationEntity()));

        UserEntity joined = teamService.acceptInvitation(rawToken, "Alice", "StrongPass123!");
        assertEquals("alice@team.dev", joined.getUsername());
        assertEquals("org-1", joined.getOrgId());
        assertEquals(UserRole.EDITOR, joined.getRole());
    }

    @Test
    void bulkEvaluateAll_evaluatesAllFlagsAndConfigsInSingleRoundTrip() {
        SdkController sdkController = new SdkController(
                featureFlagService, remoteConfigService, flagEvaluationService, evaluationAnalyticsService);

        FeatureFlagEntity f1 = new FeatureFlagEntity();
        f1.setKey("new-checkout");
        FeatureFlagEntity f2 = new FeatureFlagEntity();
        f2.setKey("ai-search");

        RemoteConfigEntity c1 = new RemoteConfigEntity();
        c1.setKey("max_retries");
        c1.setEnvironments(List.of(new EnvValue(Environment.PRODUCTION, 3)));

        when(featureFlagService.getAllByProjectId("proj-1")).thenReturn(List.of(f1, f2));
        when(remoteConfigService.getAllByProjectId("proj-1")).thenReturn(List.of(c1));
        when(flagEvaluationService.evaluate(eq("proj-1"), eq(Environment.PRODUCTION), eq("new-checkout"), any()))
                .thenReturn(new FlagEvaluationResponse("new-checkout", true, true, EvaluationReason.PERCENTAGE_ROLLOUT, Environment.PRODUCTION));
        when(flagEvaluationService.evaluate(eq("proj-1"), eq(Environment.PRODUCTION), eq("ai-search"), any()))
                .thenReturn(new FlagEvaluationResponse("ai-search", false, false, EvaluationReason.FLAG_DISABLED, Environment.PRODUCTION));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(ApiKeyFilter.ATTR_PROJECT_ID, "proj-1");
        req.setAttribute(ApiKeyFilter.ATTR_ENVIRONMENT, Environment.PRODUCTION);
        req.setAttribute(ApiKeyFilter.ATTR_API_KEY_ID, "key-1");

        FlagEvaluationRequest evalReq = new FlagEvaluationRequest("user-42", Map.of("plan", "pro"));
        ResponseEntity<BulkEvaluationResponse> response = sdkController.evaluateAll(evalReq, req);

        assertEquals(200, response.getStatusCode().value());
        BulkEvaluationResponse body = response.getBody();
        assertNotNull(body);
        assertEquals(2, body.getFlags().size());
        assertTrue(body.getFlags().get("new-checkout").isEnabled());
        assertFalse(body.getFlags().get("ai-search").isEnabled());
        assertEquals(3, body.getConfigs().get("max_retries"));
    }

    @Test
    void versioningService_recordsIncrementingSnapshotsAndReadsRollbackSnapshot() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        VersioningService versioningService = new VersioningService(versionRepository, mapper);

        List<ResourceVersionEntity> stored = new ArrayList<>();
        when(versionRepository.findFirstByProjectIdAndResourceTypeAndResourceKeyOrderByVersionDesc("proj-1", "flag", "checkout"))
                .thenAnswer(inv -> stored.isEmpty() ? Optional.empty() : Optional.of(stored.get(stored.size() - 1)));
        when(versionRepository.save(any(ResourceVersionEntity.class))).thenAnswer(inv -> {
            ResourceVersionEntity e = inv.getArgument(0);
            stored.add(e);
            return e;
        });

        FeatureFlagEntity v1Flag = new FeatureFlagEntity();
        v1Flag.setProjectId("proj-1");
        v1Flag.setKey("checkout");
        v1Flag.setDescription("v1 description");

        ResourceVersionEntity savedV1 = versioningService.recordFlagVersion(v1Flag, "alice", "Created");
        assertEquals(1, savedV1.getVersion());

        v1Flag.setDescription("v2 bad change");
        ResourceVersionEntity savedV2 = versioningService.recordFlagVersion(v1Flag, "alice", "Updated");
        assertEquals(2, savedV2.getVersion());

        when(versionRepository.findByProjectIdAndResourceTypeAndResourceKeyAndVersion("proj-1", "flag", "checkout", 1))
                .thenReturn(Optional.of(savedV1));

        FeatureFlagEntity restored = versioningService.readFlagSnapshot("proj-1", "checkout", 1);
        assertEquals("v1 description", restored.getDescription());
    }

    @Test
    void tokenRevocationService_revokesAccessJtiAndRotatesRefreshToken() {
        Map<String, Object> fakeRedis = new HashMap<>();
        doAnswer(inv -> {
            fakeRedis.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(redisService).set(anyString(), any(), anyLong());
        when(redisService.get(anyString(), any())).thenAnswer(inv -> fakeRedis.get(inv.getArgument(0)));
        doAnswer(inv -> {
            fakeRedis.remove(inv.getArgument(0));
            return null;
        }).when(redisService).delete(anyString());

        TokenRevocationService service = new TokenRevocationService(redisService);

        assertFalse(service.isTokenRevoked("jti-123", "demo@flagflow.dev", new Date()));
        service.revokeAccessToken("jti-123", 300L);
        assertTrue(service.isTokenRevoked("jti-123", "demo@flagflow.dev", new Date()));

        String refresh1 = service.issueRefreshToken("demo@flagflow.dev");
        TokenRevocationService.RotatedRefreshResult rotated = service.rotateRefreshToken(refresh1);
        assertEquals("demo@flagflow.dev", rotated.username());
        assertNotEquals(refresh1, rotated.refreshToken());

        // Old refresh token is single-use and must fail if replayed
        assertThrows(IllegalArgumentException.class, () -> service.rotateRefreshToken(refresh1));
    }
}
