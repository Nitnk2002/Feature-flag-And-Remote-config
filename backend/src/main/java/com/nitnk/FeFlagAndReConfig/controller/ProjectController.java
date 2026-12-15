package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.request.ProjectCreateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.ProjectResponse;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.ProjectService;
import com.nitnk.FeFlagAndReConfig.utils.PaginationUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects")
@Tag(name = "Projects", description = "Organization-scoped project management (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ProjectController {

    private final ProjectService projectService;
    private final AuthorizationService authorizationService;

    public ProjectController(ProjectService projectService, AuthorizationService authorizationService) {
        this.projectService = projectService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List projects for an organization", description = "Returns a paginated list of projects belonging to the authenticated user's organization, sorted by createdAt DESC, _id DESC.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated project list"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters or orgId"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "User does not belong to this organization")
    })
    @GetMapping("/org/{orgId}")
    public ResponseEntity<PageResponse<ProjectResponse>> getProjectsByOrg(
            @PathVariable String orgId,
            @Parameter(description = "Zero-based page index (default: 0)") @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default: 20, max: 100)") @RequestParam(required = false) Integer size) {
        authorizationService.verifyOrgAccess(orgId);
        Pageable pageable = PaginationUtil.createPageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<ProjectEntity> result = projectService.getProjectsByOrgId(orgId, pageable);
        return new ResponseEntity<>(PageResponse.fromPage(result, ProjectResponse::fromEntity), HttpStatus.OK);
    }

    @Operation(summary = "Create a project", description = "Creates a new project with default environments (development, staging, production) in the user's organization.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Project created"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "User does not belong to this organization"),
            @ApiResponse(responseCode = "409", description = "Project slug already exists in organization")
    })
    @PostMapping("/org/{orgId}")
    public ResponseEntity<ProjectResponse> createProject(@PathVariable String orgId, @Valid @RequestBody ProjectCreateRequest request) {
        authorizationService.verifyOrgAccess(orgId);
        ProjectEntity project = projectService.createProject(orgId, request.getName(), request.getSlug(), request.getDescription());
        return new ResponseEntity<>(ProjectResponse.fromEntity(project), HttpStatus.CREATED);
    }

    @Operation(summary = "Get project details", description = "Returns metadata for a single project belonging to the user's organization.")
    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> getProject(@PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        return ResponseEntity.ok(ProjectResponse.fromEntity(projectService.getProjectById(projectId)));
    }

    @Operation(summary = "Update project settings", description = "Updates the project name and description.")
    @PutMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable String projectId,
            @RequestBody java.util.Map<String, String> payload) {
        authorizationService.verifyProjectAccess(projectId);
        ProjectEntity updated = projectService.updateProject(
                projectId,
                payload.get("name"),
                payload.get("description"));
        return ResponseEntity.ok(ProjectResponse.fromEntity(updated));
    }

    @Operation(summary = "Delete a project", description = "Permanently deletes the specified project.")
    @DeleteMapping("/{projectId}")
    public ResponseEntity<java.util.Map<String, String>> deleteProject(@PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        projectService.deleteProject(projectId);
        return ResponseEntity.ok(java.util.Map.of("message", "Project deleted successfully"));
    }
}
