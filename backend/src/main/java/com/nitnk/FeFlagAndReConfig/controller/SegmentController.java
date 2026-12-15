package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.entity.SegmentEntity;
import com.nitnk.FeFlagAndReConfig.entity.TargetingRule;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.SegmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/segments")
@Tag(name = "User Segments", description = "Define reusable named user segments once per project and attach them to multiple feature flags")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class SegmentController {

    private final SegmentService segmentService;
    private final AuthorizationService authorizationService;

    public SegmentController(SegmentService segmentService, AuthorizationService authorizationService) {
        this.segmentService = segmentService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List reusable user segments for a project")
    @GetMapping
    public ResponseEntity<List<SegmentEntity>> listSegments(
            @PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        return ResponseEntity.ok(segmentService.listSegments(projectId));
    }

    @Operation(summary = "Create a reusable user segment")
    @PostMapping
    public ResponseEntity<SegmentEntity> createSegment(
            @PathVariable String projectId,
            @Valid @RequestBody SegmentRequest request,
            Authentication authentication) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireRole(UserRole.OWNER, UserRole.ADMIN, UserRole.EDITOR);
        SegmentEntity created = segmentService.createSegment(
                projectId,
                request.getKey(),
                request.getName(),
                request.getDescription(),
                request.getIncludedUserIds(),
                request.getRules(),
                authentication.getName()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Operation(summary = "Update a reusable user segment")
    @PutMapping("/{key}")
    public ResponseEntity<SegmentEntity> updateSegment(
            @PathVariable String projectId,
            @PathVariable String key,
            @Valid @RequestBody SegmentRequest request,
            Authentication authentication) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireRole(UserRole.OWNER, UserRole.ADMIN, UserRole.EDITOR);
        SegmentEntity updated = segmentService.updateSegment(
                projectId,
                key,
                request.getName(),
                request.getDescription(),
                request.getIncludedUserIds(),
                request.getRules(),
                authentication.getName()
        );
        return ResponseEntity.ok(updated);
    }

    @Operation(summary = "Delete a reusable user segment")
    @DeleteMapping("/{key}")
    public ResponseEntity<Void> deleteSegment(
            @PathVariable String projectId,
            @PathVariable String key) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        segmentService.deleteSegment(projectId, key);
        return ResponseEntity.noContent().build();
    }

    @Data
    public static class SegmentRequest {
        private String key;
        private String name;
        private String description;
        private List<String> includedUserIds;
        private List<TargetingRule> rules;
    }
}
