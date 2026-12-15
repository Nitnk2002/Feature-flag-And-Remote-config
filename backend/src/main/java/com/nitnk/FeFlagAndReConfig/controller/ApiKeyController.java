package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.request.ApiKeyCreateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.ApiKeyCreatedResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.ApiKeyResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.services.ApiKeyService;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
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
@RequestMapping("/api/projects/{projectId}/api-keys")
@Tag(name = "API Key Management", description = "Create, list (masked), rotate, and revoke SDK API keys (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final AuthorizationService authorizationService;

    public ApiKeyController(ApiKeyService apiKeyService, AuthorizationService authorizationService) {
        this.apiKeyService = apiKeyService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List API keys (masked)", description = "Returns paginated API key metadata with masked keyPreview only. Raw API keys and SHA-256 hashes are never returned after creation.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated masked API key list"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project")
    })
    @GetMapping
    public ResponseEntity<PageResponse<ApiKeyResponse>> getApiKeys(
            @PathVariable String projectId,
            @Parameter(description = "Zero-based page index (default: 0)") @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default: 20, max: 100)") @RequestParam(required = false) Integer size) {
        authorizationService.verifyProjectAccess(projectId);
        Pageable pageable = PaginationUtil.createPageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<ApiKeyEntity> result = apiKeyService.getApiKeysByProjectId(projectId, pageable);
        return new ResponseEntity<>(PageResponse.fromPage(result, ApiKeyResponse::fromEntity), HttpStatus.OK);
    }

    @Operation(summary = "Create an SDK API key", description = "Generates a cryptographically secure API key scoped to this project and environment, stores only its SHA-256 hash and non-secret prefix, and returns the raw key ONCE. Store it securely immediately.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "API key created (raw key returned once)"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project")
    })
    @PostMapping
    public ResponseEntity<ApiKeyCreatedResponse> createApiKey(@PathVariable String projectId, @Valid @RequestBody ApiKeyCreateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        ApiKeyService.CreatedApiKey created = apiKeyService.createApiKey(
                request.getName().trim(),
                projectId,
                request.getEnvironment(),
                request.getType(),
                getCurrentUsername()
        );
        return new ResponseEntity<>(ApiKeyCreatedResponse.fromEntity(created.entity(), created.rawKey()), HttpStatus.CREATED);
    }

    @Operation(summary = "Rotate an SDK API key", description = "Generates a new secret key, evicts the old key hash from Redis, replaces the stored hash, and returns the new raw key ONCE without exposing the old key.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "API key rotated (new raw key returned once)"),
            @ApiResponse(responseCode = "400", description = "Invalid key ID or already revoked"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied or key belongs to another project"),
            @ApiResponse(responseCode = "404", description = "API key not found")
    })
    @PostMapping("/{id}/rotate")
    public ResponseEntity<ApiKeyCreatedResponse> rotateApiKey(@PathVariable String projectId, @PathVariable String id) {
        authorizationService.verifyProjectAccess(projectId);
        ApiKeyService.CreatedApiKey rotated = apiKeyService.rotateApiKey(id, projectId, getCurrentUsername());
        return new ResponseEntity<>(ApiKeyCreatedResponse.fromEntity(rotated.entity(), rotated.rawKey()), HttpStatus.OK);
    }

    @Operation(summary = "Revoke an SDK API key", description = "Evicts the key hash from Redis and deletes the key from MongoDB so it can no longer authenticate.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "API key revoked"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied or key belongs to another project"),
            @ApiResponse(responseCode = "404", description = "API key not found")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revokeApiKey(@PathVariable String projectId, @PathVariable String id) {
        authorizationService.verifyProjectAccess(projectId);
        apiKeyService.revokeApiKey(id, projectId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "system";
    }
}
