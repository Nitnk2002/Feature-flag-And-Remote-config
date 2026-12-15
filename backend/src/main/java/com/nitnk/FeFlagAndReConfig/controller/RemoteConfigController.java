package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.request.RemoteConfigCreateRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.RemoteConfigUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.RemoteConfigResponse;
import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.RemoteConfigService;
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
@RequestMapping("/api/projects/{projectId}/remote-configs")
@Tag(name = "Remote Configurations", description = "Dashboard CRUD management for environment-scoped remote configurations (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class RemoteConfigController {

    private final RemoteConfigService remoteConfigService;
    private final AuthorizationService authorizationService;

    public RemoteConfigController(RemoteConfigService remoteConfigService, AuthorizationService authorizationService) {
        this.remoteConfigService = remoteConfigService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List remote configurations", description = "Returns a paginated list of remote configs for the project, sorted by createdAt DESC, _id DESC.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated remote config list"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project")
    })
    @GetMapping
    public ResponseEntity<PageResponse<RemoteConfigResponse>> getConfigs(
            @PathVariable String projectId,
            @Parameter(description = "Zero-based page index (default: 0)") @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default: 20, max: 100)") @RequestParam(required = false) Integer size) {
        authorizationService.verifyProjectAccess(projectId);
        Pageable pageable = PaginationUtil.createPageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RemoteConfigEntity> result = remoteConfigService.getAllByProjectId(projectId, pageable);
        return new ResponseEntity<>(PageResponse.fromPage(result, RemoteConfigResponse::fromEntity), HttpStatus.OK);
    }

    @Operation(summary = "Create a remote configuration")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Remote config created"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "409", description = "Config key already exists in this project")
    })
    @PostMapping
    public ResponseEntity<RemoteConfigResponse> createConfig(@PathVariable String projectId, @Valid @RequestBody RemoteConfigCreateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        RemoteConfigEntity entity = new RemoteConfigEntity();
        entity.setKey(request.getKey().trim());
        entity.setDescription(request.getDescription());
        entity.setValueType(request.getValueType());
        entity.setEnvironments(request.getEnvironments());
        entity.setProjectId(projectId);

        RemoteConfigEntity created = remoteConfigService.createRemoteConfig(entity, getCurrentUsername());
        return new ResponseEntity<>(RemoteConfigResponse.fromEntity(created), HttpStatus.CREATED);
    }

    @Operation(summary = "Update a remote configuration (PUT)", description = "Updates provided fields while preserving omitted fields, projectId, key, createdAt, and createdBy.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remote config updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or config not found")
    })
    @PutMapping("/{key}")
    public ResponseEntity<RemoteConfigResponse> updateConfig(@PathVariable String projectId, @PathVariable String key, @Valid @RequestBody RemoteConfigUpdateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        RemoteConfigEntity updated = remoteConfigService.updateRemoteConfig(key, projectId, request, getCurrentUsername());
        return new ResponseEntity<>(RemoteConfigResponse.fromEntity(updated), HttpStatus.OK);
    }

    @Operation(summary = "Partially update a remote configuration (PATCH)", description = "Merges non-null fields onto the existing config while preserving omitted fields and creation metadata.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remote config updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project or config not found")
    })
    @PatchMapping("/{key}")
    public ResponseEntity<RemoteConfigResponse> patchConfig(@PathVariable String projectId, @PathVariable String key, @Valid @RequestBody RemoteConfigUpdateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        RemoteConfigEntity updated = remoteConfigService.updateRemoteConfig(key, projectId, request, getCurrentUsername());
        return new ResponseEntity<>(RemoteConfigResponse.fromEntity(updated), HttpStatus.OK);
    }

    @Operation(summary = "Delete a remote configuration by ID", description = "Deletes the remote config after verifying that both the project and the config belong to the caller.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Remote config deleted"),
            @ApiResponse(responseCode = "400", description = "Invalid ID"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied or config belongs to another project"),
            @ApiResponse(responseCode = "404", description = "Project or config not found")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteConfig(@PathVariable String projectId, @PathVariable String id) {
        authorizationService.verifyProjectAccess(projectId);
        remoteConfigService.deleteRemoteConfig(id, projectId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    @Operation(summary = "List version snapshots for a remote config")
    @GetMapping("/{key}/versions")
    public ResponseEntity<java.util.List<com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity>> getConfigVersions(
            @PathVariable String projectId, @PathVariable String key) {
        authorizationService.verifyProjectAccess(projectId);
        return ResponseEntity.ok(remoteConfigService.getConfigVersions(projectId, key));
    }

    @Operation(summary = "1-click rollback of a remote config to a previous version")
    @PostMapping("/{key}/rollback/{version}")
    public ResponseEntity<RemoteConfigResponse> rollbackConfig(
            @PathVariable String projectId,
            @PathVariable String key,
            @PathVariable int version) {
        authorizationService.verifyProjectAccess(projectId);
        RemoteConfigEntity rolledBack = remoteConfigService.rollbackConfig(projectId, key, version, getCurrentUsername());
        return ResponseEntity.ok(RemoteConfigResponse.fromEntity(rolledBack));
    }

    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "system";
    }
}
