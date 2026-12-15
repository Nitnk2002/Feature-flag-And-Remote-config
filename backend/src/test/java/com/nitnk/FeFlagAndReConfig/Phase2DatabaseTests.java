package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.dto.request.UserSignupRequest;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class Phase2DatabaseTests {

    @Mock private UserRepository userRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private FeatureFlagRepository featureFlagRepository;
    @Mock private RemoteConfigRepository remoteConfigRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OrganizationService organizationService;
    @Mock private ProjectService projectService;

    @Test
    void duplicateUsername_throwsDuplicateResourceException() {
        UserService service = new UserService(userRepository, passwordEncoder, organizationService, projectService);

        UserSignupRequest req = new UserSignupRequest();
        req.setUsername("alice@example.com");
        req.setEmail("alice@example.com");
        req.setPassword("secret");

        when(userRepository.existsByUsername("alice@example.com")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.saveEntry(req));
        verify(userRepository, never()).save(any());
    }

    @Test
    void duplicateNormalizedEmail_throwsDuplicateResourceException() {
        UserService service = new UserService(userRepository, passwordEncoder, organizationService, projectService);

        UserSignupRequest req = new UserSignupRequest();
        req.setUsername("alice2");
        req.setEmail("  ALICE@Example.COM ");
        req.setPassword("secret");

        when(userRepository.existsByUsername("alice2")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> service.saveEntry(req));
        verify(userRepository, never()).save(any());
    }

    @Test
    void duplicateFlagKeyInSameProject_rejected_butAllowedInDifferentProject() {
        FeatureFlagService service = new FeatureFlagService(featureFlagRepository, auditLogService);

        FeatureFlagEntity flagP1 = new FeatureFlagEntity();
        flagP1.setKey("dark-mode");
        flagP1.setProjectId("proj-1");

        FeatureFlagEntity flagP2 = new FeatureFlagEntity();
        flagP2.setKey("dark-mode");
        flagP2.setProjectId("proj-2");

        when(featureFlagRepository.existsByKeyAndProjectId("dark-mode", "proj-1")).thenReturn(true);
        when(featureFlagRepository.existsByKeyAndProjectId("dark-mode", "proj-2")).thenReturn(false);
        when(featureFlagRepository.save(any(FeatureFlagEntity.class))).thenAnswer(inv -> {
            FeatureFlagEntity saved = inv.getArgument(0);
            saved.setId("flag-2");
            return saved;
        });

        assertThrows(DuplicateResourceException.class, () -> service.createFeatureFlag(flagP1, "alice"));
        FeatureFlagEntity created = assertDoesNotThrow(() -> service.createFeatureFlag(flagP2, "alice"));
        assertEquals("proj-2", created.getProjectId());
        assertEquals("dark-mode", created.getKey());
    }

    @Test
    void duplicateRemoteConfigKeyInSameProject_rejected_butAllowedInDifferentProject() {
        RemoteConfigService service = new RemoteConfigService(remoteConfigRepository, auditLogService);

        RemoteConfigEntity cfgP1 = new RemoteConfigEntity();
        cfgP1.setKey("max_retries");
        cfgP1.setProjectId("proj-1");

        RemoteConfigEntity cfgP2 = new RemoteConfigEntity();
        cfgP2.setKey("max_retries");
        cfgP2.setProjectId("proj-2");

        when(remoteConfigRepository.existsByKeyAndProjectId("max_retries", "proj-1")).thenReturn(true);
        when(remoteConfigRepository.existsByKeyAndProjectId("max_retries", "proj-2")).thenReturn(false);
        when(remoteConfigRepository.save(any(RemoteConfigEntity.class))).thenAnswer(inv -> {
            RemoteConfigEntity saved = inv.getArgument(0);
            saved.setId("cfg-2");
            return saved;
        });

        assertThrows(DuplicateResourceException.class, () -> service.createRemoteConfig(cfgP1, "alice"));
        RemoteConfigEntity created = assertDoesNotThrow(() -> service.createRemoteConfig(cfgP2, "alice"));
        assertEquals("proj-2", created.getProjectId());
        assertEquals("max_retries", created.getKey());
    }

    @Test
    void invalidOrBlankIds_throwIllegalArgumentException_mappedTo400() {
        AuthorizationService authService = new AuthorizationService(userRepository, projectRepository);
        assertThrows(IllegalArgumentException.class, () -> authService.verifyOrgAccess("  "));
        assertThrows(IllegalArgumentException.class, () -> authService.verifyProjectAccess(""));

        RemoteConfigService remoteService = new RemoteConfigService(remoteConfigRepository, auditLogService);
        assertThrows(IllegalArgumentException.class, () -> remoteService.deleteRemoteConfig(" ", "proj-1"));

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var res = handler.handleIllegalArgument(
                new IllegalArgumentException("Invalid project ID"),
                new MockHttpServletRequest("GET", "/api/projects/ /flags")
        );
        assertEquals(400, res.getStatusCode().value());
    }

    @Test
    void duplicateKeyExceptions_mappedTo409Conflict() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/projects/p1/flags");

        var res1 = handler.handleDuplicateResource(new DuplicateResourceException("Duplicate key"), req);
        assertEquals(409, res1.getStatusCode().value());
        assertEquals("Duplicate key", res1.getBody().getMessage());

        var res2 = handler.handleMongoDuplicateKey(new DuplicateKeyException("E11000 duplicate key error"), req);
        assertEquals(409, res2.getStatusCode().value());
        assertNotNull(res2.getBody().getMessage());
    }

    @Test
    void repositoryScoping_andTimestampPreservationOnUpdate() {
        FeatureFlagService flagService = new FeatureFlagService(featureFlagRepository, auditLogService);

        when(featureFlagRepository.deleteByKeyAndProjectId("dark-mode", "proj-1")).thenReturn(1L);
        when(featureFlagRepository.deleteByKeyAndProjectId("dark-mode", "proj-2")).thenReturn(0L);
        assertTrue(flagService.deleteFeatureFlag("dark-mode", "proj-1"));
        assertFalse(flagService.deleteFeatureFlag("dark-mode", "proj-2"));

        LocalDateTime originalCreatedAt = LocalDateTime.of(2025, 1, 1, 10, 0);
        FeatureFlagEntity existing = new FeatureFlagEntity();
        existing.setId("flag-1");
        existing.setProjectId("proj-1");
        existing.setCreatedAt(originalCreatedAt);
        existing.setCreatedBy("creator");

        FeatureFlagEntity incoming = new FeatureFlagEntity();
        incoming.setId("flag-1");
        incoming.setProjectId("proj-1");
        incoming.setCreatedAt(null);
        incoming.setCreatedBy(null);

        when(featureFlagRepository.findById("flag-1")).thenReturn(Optional.of(existing));
        when(featureFlagRepository.save(any(FeatureFlagEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        FeatureFlagEntity updated = flagService.updateFeatureFlag(incoming, "editor");
        assertEquals(originalCreatedAt, updated.getCreatedAt());
        assertEquals("creator", updated.getCreatedBy());
        assertEquals("editor", updated.getUpdatedBy());
    }

    @Test
    void entitiesDefineExpectedMongoIndexes() throws NoSuchFieldException {
        assertTrue(UserEntity.class.getDeclaredField("username").getAnnotation(Indexed.class).unique());
        assertTrue(UserEntity.class.getDeclaredField("email").getAnnotation(Indexed.class).unique());
        assertTrue(OrganizationEntity.class.getDeclaredField("slug").getAnnotation(Indexed.class).unique());
        assertTrue(java.util.Arrays.stream(ProjectEntity.class.getAnnotation(org.springframework.data.mongodb.core.index.CompoundIndexes.class).value())
                .anyMatch(idx -> idx.unique() && "org_slug_unique_idx".equals(idx.name())));
        assertTrue(java.util.Arrays.stream(FeatureFlagEntity.class.getAnnotation(org.springframework.data.mongodb.core.index.CompoundIndexes.class).value())
                .anyMatch(idx -> idx.unique() && "project_flag_key_unique_idx".equals(idx.name())));
        assertTrue(java.util.Arrays.stream(RemoteConfigEntity.class.getAnnotation(org.springframework.data.mongodb.core.index.CompoundIndexes.class).value())
                .anyMatch(idx -> idx.unique() && "project_config_key_unique_idx".equals(idx.name())));
        assertTrue(ApiKeyEntity.class.getDeclaredField("keyHash").getAnnotation(Indexed.class).unique());
        assertNotNull(AuditLogEntity.class.getAnnotation(CompoundIndex.class));
    }
}
