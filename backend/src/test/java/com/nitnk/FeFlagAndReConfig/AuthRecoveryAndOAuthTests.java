package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import com.nitnk.FeFlagAndReConfig.services.OrganizationService;
import com.nitnk.FeFlagAndReConfig.services.ProjectService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import com.nitnk.FeFlagAndReConfig.services.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthRecoveryAndOAuthTests {

    @Mock private UserRepository userRepository;
    @Mock private OrganizationService organizationService;
    @Mock private ProjectService projectService;
    @Mock private RedisService redisService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Test
    void initiateAndResetPassword_updatesPasswordAndEvictsOneTimeToken() {
        UserService userService = new UserService(userRepository, passwordEncoder, organizationService, projectService, redisService);

        UserEntity user = new UserEntity();
        user.setUsername("demo@flagflow.dev");
        user.setPassword(passwordEncoder.encode("OldPass123!"));

        when(userRepository.findByUsername("demo@flagflow.dev")).thenReturn(user);

        String rawToken = userService.initiatePasswordReset("demo@flagflow.dev");
        assertNotNull(rawToken);
        assertFalse(rawToken.isBlank());

        ArgumentCaptor<String> redisKeyCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisService).set(redisKeyCaptor.capture(), eq("demo@flagflow.dev"), eq(900L));
        String storedHashKey = redisKeyCaptor.getValue();
        assertTrue(storedHashKey.startsWith("PWD-RESET:"));
        assertFalse(storedHashKey.contains(rawToken), "Raw reset token must never be stored directly in Redis");

        when(redisService.get(storedHashKey, String.class)).thenReturn("demo@flagflow.dev");

        userService.resetPassword(rawToken, "NewSecurePass456!");

        assertTrue(passwordEncoder.matches("NewSecurePass456!", user.getPassword()));
        verify(userRepository).save(user);
        verify(redisService).delete(storedHashKey);
    }

    @Test
    void resetPassword_rejectsInvalidOrExpiredToken() {
        UserService userService = new UserService(userRepository, passwordEncoder, organizationService, projectService, redisService);
        when(redisService.get(anyString(), eq(String.class))).thenReturn(null);

        assertThrows(IllegalArgumentException.class,
                () -> userService.resetPassword("bogus-token", "NewSecurePass456!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void findOrCreateOAuthUser_provisionsNewUserAndOrgWhenNotPresent() {
        UserService userService = new UserService(userRepository, passwordEncoder, organizationService, projectService, redisService);

        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-gh-1");
        org.setSlug("octocat");

        ProjectEntity project = new ProjectEntity();
        project.setId("proj-gh-1");
        project.setSlug("web-app");

        when(userRepository.findByUsername("octocat")).thenReturn(null);
        when(userRepository.findByEmail("octocat@github.com")).thenReturn(null);
        when(userRepository.findByUsername("octocat@github.com")).thenReturn(null);
        when(organizationService.getOrgBySlug("octocat")).thenReturn(null);
        when(organizationService.createOrganization(anyString(), eq("octocat"), eq("hobby"))).thenReturn(org);
        when(projectService.createProject(eq("org-gh-1"), anyString(), eq("web-app"), anyString())).thenReturn(project);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserEntity created = userService.findOrCreateOAuthUser("octocat", "octocat@github.com", "The Octocat");

        assertEquals("octocat@github.com", created.getUsername());
        assertEquals("org-gh-1", created.getOrgId());
        assertNotNull(created.getPassword());
    }
}
