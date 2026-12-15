package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.TeamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/projects/{projectId}/team")
@Tag(name = "Team & RBAC", description = "Organization member management, role assignment, and email invitations")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class TeamController {

    private final TeamService teamService;
    private final AuthorizationService authorizationService;

    public TeamController(TeamService teamService, AuthorizationService authorizationService) {
        this.teamService = teamService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List organization members and pending invitations")
    @GetMapping
    public ResponseEntity<Map<String, Object>> getTeam(@PathVariable String projectId) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);
        UserEntity currentUser = authorizationService.getCurrentUser();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("orgId", project.getOrgId());
        body.put("currentUserId", currentUser.getId());
        body.put("currentUserRole", currentUser.getRole() != null ? currentUser.getRole().name() : UserRole.VIEWER.name());
        body.put("members", teamService.listMembers(project.getOrgId()));
        body.put("invitations", teamService.listInvitations(project.getOrgId()));
        return ResponseEntity.ok(body);
    }

    @Operation(summary = "Invite a team member by email (ADMIN/OWNER only)")
    @PostMapping("/invite")
    public ResponseEntity<Map<String, Object>> inviteMember(
            @PathVariable String projectId,
            @RequestBody Map<String, String> payload) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);
        UserEntity actor = authorizationService.requireAdminOrOwner();
        String email = payload.get("email");
        String roleStr = payload.getOrDefault("role", "viewer");
        UserRole role = UserRole.fromValue(roleStr);

        Map<String, Object> created = teamService.inviteMember(project.getOrgId(), email, role, actor);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @Operation(summary = "Update a team member's role (ADMIN/OWNER only)")
    @PutMapping("/members/{userId}/role")
    public ResponseEntity<Map<String, Object>> updateMemberRole(
            @PathVariable String projectId,
            @PathVariable String userId,
            @RequestBody Map<String, String> payload) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);
        UserEntity actor = authorizationService.requireAdminOrOwner();
        UserRole newRole = UserRole.fromValue(payload.get("role"));
        return ResponseEntity.ok(teamService.updateMemberRole(project.getOrgId(), userId, newRole, actor));
    }

    @Operation(summary = "Remove a member from the organization (ADMIN/OWNER only)")
    @DeleteMapping("/members/{userId}")
    public ResponseEntity<Map<String, String>> removeMember(
            @PathVariable String projectId,
            @PathVariable String userId) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);
        UserEntity actor = authorizationService.requireAdminOrOwner();
        teamService.removeMember(project.getOrgId(), userId, actor);
        return ResponseEntity.ok(Map.of("message", "Member removed successfully"));
    }

    @Operation(summary = "Revoke a pending invitation (ADMIN/OWNER only)")
    @DeleteMapping("/invitations/{invitationId}")
    public ResponseEntity<Map<String, String>> revokeInvitation(
            @PathVariable String projectId,
            @PathVariable String invitationId) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        teamService.revokeInvitation(project.getOrgId(), invitationId);
        return ResponseEntity.ok(Map.of("message", "Invitation revoked"));
    }
}
