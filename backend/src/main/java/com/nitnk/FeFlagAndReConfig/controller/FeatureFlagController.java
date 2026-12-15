package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.request.FeatureFlagCreateRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.FeatureFlagUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.FeatureFlagResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.FeatureFlagService;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/flags")
@Tag(name = "Feature Flags", description = "Dashboard CRUD management for project feature flags (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class FeatureFlagController {

    private final FeatureFlagService featureFlagService;
    private final AuthorizationService authorizationService;

    public FeatureFlagController(FeatureFlagService featureFlagService, AuthorizationService authorizationService) {
        this.featureFlagService = featureFlagService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List feature flags", description = "Returns a paginated list of feature flags for the project, sorted by createdAt DESC, _id DESC.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated feature flag list"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project not found")
    })
    @GetMapping
    public ResponseEntity<PageResponse<FeatureFlagResponse>> getFlags(
            @PathVariable String projectId,
            @Parameter(description = "Zero-based page index (default: 0)") @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default: 20, max: 100)") @RequestParam(required = false) Integer size) {
        authorizationService.verifyProjectAccess(projectId);
        Pageable pageable = PaginationUtil.createPageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<FeatureFlagEntity> result = featureFlagService.getAllByProjectId(projectId, pageable);
        return new ResponseEntity<>(PageResponse.fromPage(result, FeatureFlagResponse::fromEntity), HttpStatus.OK);
    }

    @Operation(summary = "Get a feature flag by key")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feature flag found"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or flag not found")
    })
    @GetMapping("/{key}")
    public ResponseEntity<FeatureFlagResponse> getFlag(@PathVariable String projectId, @PathVariable String key) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity flag = featureFlagService.getFlagByKeyAndProject(key, projectId);
        if (flag == null) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }
        return new ResponseEntity<>(FeatureFlagResponse.fromEntity(flag), HttpStatus.OK);
    }

    @Operation(summary = "Create a feature flag", description = "Creates a feature flag with environment-specific targeting rules and rollout percentages (0-100). Evicts cached flag configs.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Feature flag created"),
            @ApiResponse(responseCode = "400", description = "Validation error (e.g. invalid rollout percentage or duplicate environments)"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "409", description = "Flag key already exists in this project")
    })
    @PostMapping
    public ResponseEntity<FeatureFlagResponse> createFlag(@PathVariable String projectId, @Valid @RequestBody FeatureFlagCreateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity entity = new FeatureFlagEntity();
        entity.setKey(request.getKey().trim());
        entity.setName(request.getName().trim());
        entity.setDescription(request.getDescription());
        entity.setType(request.getType());
        entity.setTags(request.getTags());
        entity.setEnvironments(request.getEnvironments());
        entity.setProjectId(projectId);

        String username = getCurrentUsername();
        FeatureFlagEntity created = featureFlagService.createFeatureFlag(entity, username);
        return new ResponseEntity<>(FeatureFlagResponse.fromEntity(created), HttpStatus.CREATED);
    }

    @Operation(summary = "Update a feature flag (PUT)", description = "Updates provided fields while preserving omitted fields, projectId, key, evaluations, createdAt, and createdBy. Evicts Redis flag cache.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feature flag updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or flag not found")
    })
    @PutMapping("/{key}")
    public ResponseEntity<FeatureFlagResponse> updateFlag(@PathVariable String projectId, @PathVariable String key, @Valid @RequestBody FeatureFlagUpdateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity updated = featureFlagService.updateFeatureFlag(key, projectId, request, getCurrentUsername());
        return new ResponseEntity<>(FeatureFlagResponse.fromEntity(updated), HttpStatus.OK);
    }

    @Operation(summary = "Partially update a feature flag (PATCH)", description = "Merges non-null fields onto the existing flag while preserving omitted fields and creation metadata. Evicts Redis flag cache.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Feature flag updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or flag not found")
    })
    @PatchMapping("/{key}")
    public ResponseEntity<FeatureFlagResponse> patchFlag(@PathVariable String projectId, @PathVariable String key, @Valid @RequestBody FeatureFlagUpdateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity updated = featureFlagService.updateFeatureFlag(key, projectId, request, getCurrentUsername());
        return new ResponseEntity<>(FeatureFlagResponse.fromEntity(updated), HttpStatus.OK);
    }

    @Operation(summary = "Delete a feature flag", description = "Deletes the flag within the specified project and evicts cached Redis entries.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Feature flag deleted"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or flag not found")
    })
    @DeleteMapping("/{key}")
    public ResponseEntity<Void> deleteFlag(@PathVariable String projectId, @PathVariable String key) {
        authorizationService.verifyProjectAccess(projectId);
        if (!featureFlagService.deleteFeatureFlag(key, projectId)) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    @Operation(summary = "Dashboard preview evaluation counter", description = "Legacy dashboard endpoint that increments the stored MongoDB evaluation counter and returns the full FeatureFlagResponse. For deterministic targeting and percentage rollout evaluation, use the SDK endpoint POST /api/client/flags/{flagKey}/evaluate.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Flag counter incremented and returned"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or flag not found")
    })
    @PostMapping("/{key}/evaluate")
    public ResponseEntity<FeatureFlagResponse> evaluateFlag(@PathVariable String projectId, @PathVariable String key, @RequestParam(required = false) String env) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity evaluated = featureFlagService.evaluateFeatureFlag(key, projectId, env);
        if (evaluated == null) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }
        return new ResponseEntity<>(FeatureFlagResponse.fromEntity(evaluated), HttpStatus.OK);
    }

    @Operation(summary = "List version snapshots for a feature flag")
    @GetMapping("/{key}/versions")
    public ResponseEntity<java.util.List<com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity>> getFlagVersions(
            @PathVariable String projectId, @PathVariable String key) {
        authorizationService.verifyProjectAccess(projectId);
        return ResponseEntity.ok(featureFlagService.getFlagVersions(projectId, key));
    }

    @Operation(summary = "1-click rollback of a feature flag to a previous version")
    @PostMapping("/{key}/rollback/{version}")
    public ResponseEntity<FeatureFlagResponse> rollbackFlag(
            @PathVariable String projectId,
            @PathVariable String key,
            @PathVariable int version) {
        authorizationService.verifyProjectAccess(projectId);
        FeatureFlagEntity rolledBack = featureFlagService.rollbackFlag(projectId, key, version, getCurrentUsername());
        return ResponseEntity.ok(FeatureFlagResponse.fromEntity(rolledBack));
    }

    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "system";
    }
}
