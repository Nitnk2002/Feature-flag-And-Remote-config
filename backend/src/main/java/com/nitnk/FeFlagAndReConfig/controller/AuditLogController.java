package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.response.AuditLogResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import com.nitnk.FeFlagAndReConfig.services.AuditLogService;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.utils.PaginationUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/audit-logs")
@Tag(name = "Audit Logs", description = "Project-scoped change history audit logs (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AuditLogController {

    private final AuditLogService auditLogService;
    private final AuthorizationService authorizationService;

    public AuditLogController(AuditLogService auditLogService, AuthorizationService authorizationService) {
        this.auditLogService = auditLogService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List audit logs", description = "Returns paginated audit logs for the project sorted by timestamp DESC, _id DESC.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated audit log list"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameters"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project")
    })
    @GetMapping
    public ResponseEntity<PageResponse<AuditLogResponse>> getLogs(
            @PathVariable String projectId,
            @Parameter(description = "Zero-based page index (default: 0)") @RequestParam(required = false) Integer page,
            @Parameter(description = "Page size (default: 20, max: 100)") @RequestParam(required = false) Integer size) {
        authorizationService.verifyProjectAccess(projectId);
        Pageable pageable = PaginationUtil.createPageable(page, size, Sort.by(Sort.Direction.DESC, "timestamp"));
        Page<AuditLogEntity> result = auditLogService.getLogsByProjectId(projectId, pageable);
        return new ResponseEntity<>(PageResponse.fromPage(result, AuditLogResponse::fromEntity), HttpStatus.OK);
    }
}
