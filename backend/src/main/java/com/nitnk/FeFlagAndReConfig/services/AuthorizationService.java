package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.ProjectRepository;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
public class AuthorizationService {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    public AuthorizationService(UserRepository userRepository, ProjectRepository projectRepository) {
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
    }

    public UserEntity getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null
                || "anonymousUser".equals(auth.getName())) {
            throw new AccessDeniedException("Authentication is required");
        }
        UserEntity user = userRepository.findByUsername(auth.getName());
        if (user == null) {
            throw new AccessDeniedException("Authenticated user not found");
        }
        return user;
    }

    public void verifyOrgAccess(String orgId) {
        if (orgId == null || orgId.isBlank()) {
            throw new IllegalArgumentException("Invalid organization ID");
        }
        UserEntity currentUser = getCurrentUser();
        if (currentUser.getOrgId() == null || !orgId.equals(currentUser.getOrgId())) {
            throw new AccessDeniedException("Access denied: you do not belong to this organization");
        }
    }

    public ProjectEntity verifyProjectAccess(String projectId) {
        if (projectId == null || projectId.isBlank()) {
            throw new IllegalArgumentException("Invalid project ID");
        }
        UserEntity currentUser = getCurrentUser();
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        if (project.getOrgId() == null || currentUser.getOrgId() == null
                || !project.getOrgId().equals(currentUser.getOrgId())) {
            throw new AccessDeniedException("Access denied: you do not have access to this project");
        }
        return project;
    }

    public UserEntity requireRole(UserRole... allowedRoles) {
        UserEntity currentUser = getCurrentUser();
        UserRole role = currentUser.getRole() != null ? currentUser.getRole() : UserRole.VIEWER;
        boolean permitted = Arrays.asList(allowedRoles).contains(role);
        if (!permitted) {
            throw new AccessDeniedException(
                    "Insufficient permissions: role " + role.name() + " is not permitted for this action");
        }
        return currentUser;
    }

    public UserEntity requireAdminOrOwner() {
        return requireRole(UserRole.OWNER, UserRole.ADMIN);
    }

    /**
     * Enforces environment-scoped RBAC:
     * - VIEWER: read-only (never allowed to modify any environment)
     * - EDITOR: may modify DEVELOPMENT and STAGING only
     * - ADMIN / OWNER: may modify all environments including PRODUCTION
     */
    public UserEntity requireEnvironmentWritePermission(Environment environment) {
        UserEntity currentUser = getCurrentUser();
        UserRole role = currentUser.getRole() != null ? currentUser.getRole() : UserRole.VIEWER;
        if (role == UserRole.VIEWER) {
            throw new AccessDeniedException("VIEWER role is read-only and cannot modify flags or configs");
        }
        if (environment == Environment.PRODUCTION && role == UserRole.EDITOR) {
            throw new AccessDeniedException("EDITOR role cannot modify PRODUCTION environment; ADMIN or OWNER required");
        }
        return currentUser;
    }
}
