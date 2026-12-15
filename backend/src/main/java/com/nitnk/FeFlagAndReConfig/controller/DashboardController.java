package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.response.DashboardStatsResponse;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.EvaluationAnalyticsService;
import com.nitnk.FeFlagAndReConfig.services.FeatureFlagService;
import com.nitnk.FeFlagAndReConfig.services.RemoteConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects/{projectId}/dashboard")
@Tag(name = "Dashboard / Analytics", description = "Real project metrics backed by indexed MongoDB counts and Redis daily counters (JWT required)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class DashboardController {

    private final FeatureFlagService featureFlagService;
    private final RemoteConfigService remoteConfigService;
    private final AuthorizationService authorizationService;
    private final UserRepository userRepository;
    private final EvaluationAnalyticsService evaluationAnalyticsService;

    public DashboardController(
            FeatureFlagService featureFlagService,
            RemoteConfigService remoteConfigService,
            AuthorizationService authorizationService,
            UserRepository userRepository,
            EvaluationAnalyticsService evaluationAnalyticsService) {
        this.featureFlagService = featureFlagService;
        this.remoteConfigService = remoteConfigService;
        this.authorizationService = authorizationService;
        this.userRepository = userRepository;
        this.evaluationAnalyticsService = evaluationAnalyticsService;
    }

    @Operation(summary = "Get dashboard statistics", description = "Returns totalFlags, activeFlags (ENABLED), totalConfigs, evaluationsToday (UTC Redis counter), connectedSdks (distinct API keys active today UTC), and teamMembers (org user count).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dashboard statistics"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Access denied to project"),
            @ApiResponse(responseCode = "404", description = "Project not found")
    })
    @GetMapping("/stats")
    public ResponseEntity<DashboardStatsResponse> getStats(@PathVariable String projectId) {
        ProjectEntity project = authorizationService.verifyProjectAccess(projectId);

        long totalFlags = featureFlagService.countByProjectId(projectId);
        long activeFlags = featureFlagService.countActiveByProjectId(projectId);
        long totalConfigs = remoteConfigService.countByProjectId(projectId);
        long evaluationsToday = evaluationAnalyticsService.getEvaluationsToday(projectId);
        long connectedSdks = evaluationAnalyticsService.getConnectedSdksToday(projectId);
        long teamMembers = project.getOrgId() != null ? userRepository.countByOrgId(project.getOrgId()) : 0L;

        DashboardStatsResponse stats = new DashboardStatsResponse(
                totalFlags,
                activeFlags,
                totalConfigs,
                evaluationsToday,
                connectedSdks,
                teamMembers
        );
        return new ResponseEntity<>(stats, HttpStatus.OK);
    }
}
