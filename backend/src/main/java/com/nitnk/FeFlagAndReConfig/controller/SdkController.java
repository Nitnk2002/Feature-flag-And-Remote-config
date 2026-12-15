package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.BulkEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.FeatureFlagResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.RemoteConfigResponse;
import com.nitnk.FeFlagAndReConfig.entity.EnvValue;
import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.services.EvaluationAnalyticsService;
import com.nitnk.FeFlagAndReConfig.services.FeatureFlagService;
import com.nitnk.FeFlagAndReConfig.services.FlagEvaluationService;
import com.nitnk.FeFlagAndReConfig.services.FlagStreamService;
import com.nitnk.FeFlagAndReConfig.services.RemoteConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

@RestController
@RequestMapping("/api/client")
@Tag(name = "SDK / Client APIs", description = "Read-only, project- and environment-scoped SDK endpoints authenticated via X-API-KEY header and protected by Redis rate limiting")
@SecurityRequirement(name = OpenApiConfig.API_KEY_AUTH_SCHEME)
public class SdkController {

    private final FeatureFlagService featureFlagService;
    private final RemoteConfigService remoteConfigService;
    private final FlagEvaluationService flagEvaluationService;
    private final EvaluationAnalyticsService evaluationAnalyticsService;
    private FlagStreamService flagStreamService;

    @Autowired(required = false)
    public void setFlagStreamService(FlagStreamService flagStreamService) {
        this.flagStreamService = flagStreamService;
    }

    @Autowired
    public SdkController(
            FeatureFlagService featureFlagService,
            RemoteConfigService remoteConfigService,
            FlagEvaluationService flagEvaluationService,
            EvaluationAnalyticsService evaluationAnalyticsService) {
        this.featureFlagService = featureFlagService;
        this.remoteConfigService = remoteConfigService;
        this.flagEvaluationService = flagEvaluationService;
        this.evaluationAnalyticsService = evaluationAnalyticsService;
    }

    public SdkController(FeatureFlagService featureFlagService, RemoteConfigService remoteConfigService) {
        this(featureFlagService, remoteConfigService, null, null);
    }

    @Operation(summary = "Evaluate a feature flag deterministically", description = "Read-only evaluation scoped strictly to the authenticated API key's project and environment. Precedence: FLAG_NOT_FOUND -> FLAG_DISABLED -> targetedUserIds / attribute rules (ALL/ANY) -> deterministic SHA-256 percentage rollout (0-99) -> DEFAULT. Includes X-RateLimit-* response headers.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Deterministic evaluation result (including safe FLAG_NOT_FOUND fallback)"),
            @ApiResponse(responseCode = "400", description = "Validation error (missing userId or malformed JSON)"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded (see Retry-After header)")
    })
    @PostMapping("/flags/{flagKey}/evaluate")
    public ResponseEntity<FlagEvaluationResponse> evaluateFlag(
            @PathVariable String flagKey,
            @Valid @RequestBody FlagEvaluationRequest request,
            HttpServletRequest httpRequest) {
        String projectId = (String) httpRequest.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) httpRequest.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) httpRequest.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        FlagEvaluationResponse response = flagEvaluationService.evaluate(projectId, environment, flagKey, request);
        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordEvaluation(projectId, environment, flagKey, response.isEnabled(), apiKeyId);
        }
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @Operation(summary = "Bulk evaluate all flags and remote configs", description = "Evaluates every feature flag for the user context and returns all environment-scoped remote config values in a single round-trip, avoiding N+1 SDK startup calls.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All evaluated flags and remote configs for the API key's environment"),
            @ApiResponse(responseCode = "400", description = "Validation error (missing userId)"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded")
    })
    @PostMapping("/flags/evaluate-all")
    public ResponseEntity<BulkEvaluationResponse> evaluateAll(
            @Valid @RequestBody FlagEvaluationRequest request,
            HttpServletRequest httpRequest) {
        String projectId = (String) httpRequest.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) httpRequest.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) httpRequest.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }

        java.util.Map<String, FlagEvaluationResponse> evaluatedFlags = new java.util.LinkedHashMap<>();
        List<FeatureFlagEntity> allFlags = featureFlagService.getAllByProjectId(projectId);
        if (allFlags != null) {
            for (FeatureFlagEntity flag : allFlags) {
                if (flag == null || flag.getKey() == null) continue;
                FlagEvaluationResponse eval = flagEvaluationService.evaluate(projectId, environment, flag.getKey(), request);
                evaluatedFlags.put(flag.getKey(), eval);
                if (evaluationAnalyticsService != null) {
                    evaluationAnalyticsService.recordEvaluation(projectId, environment, flag.getKey(), eval.isEnabled(), apiKeyId);
                }
            }
        }

        java.util.Map<String, Object> evaluatedConfigs = new java.util.LinkedHashMap<>();
        List<RemoteConfigEntity> allConfigs = remoteConfigService.getAllByProjectId(projectId);
        if (allConfigs != null) {
            for (RemoteConfigEntity cfg : allConfigs) {
                if (cfg == null || cfg.getKey() == null || cfg.getEnvironments() == null) continue;
                for (EnvValue ev : cfg.getEnvironments()) {
                    if (ev != null && environment.equals(ev.getEnvironment())) {
                        evaluatedConfigs.put(cfg.getKey(), ev.getValue());
                        break;
                    }
                }
            }
        }

        BulkEvaluationResponse bulk = new BulkEvaluationResponse(
                environment,
                request.getUserId().trim(),
                java.time.Instant.now(),
                evaluatedFlags,
                evaluatedConfigs
        );
        return new ResponseEntity<>(bulk, HttpStatus.OK);
    }

    @Operation(summary = "Real-time SSE stream for flag & config updates", description = "Opens a Server-Sent Events stream scoped strictly to the API key's project and environment. Connected SDKs receive instant push notifications when flags or remote configs change.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "SSE stream opened"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY")
    })
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamUpdates(HttpServletRequest request) {
        String projectId = (String) request.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) request.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) request.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }
        if (flagStreamService == null) {
            SseEmitter fallback = new SseEmitter(0L);
            fallback.complete();
            return fallback;
        }
        return flagStreamService.subscribe(projectId, environment);
    }

    @Operation(summary = "List scoped feature flags", description = "Returns all flags for the API key's project, filtered to only the API key's environment. Supports ETag / If-None-Match conditional requests.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Environment-scoped flags"),
            @ApiResponse(responseCode = "304", description = "Not Modified (ETag matched)"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded")
    })
    @GetMapping("/flags")
    public ResponseEntity<List<FeatureFlagResponse>> getScopedFlags(HttpServletRequest request) {
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        String projectId = (String) request.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) request.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) request.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }

        List<FeatureFlagResponse> scopedFlags = featureFlagService.getAllByProjectId(projectId).stream()
                .map(flag -> scopeFlagToEnvironment(flag, environment))
                .toList();

        String etag = computeEtag("flags:" + projectId + ":" + environment.name() + ":" + scopedFlags.hashCode());
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(scopedFlags);
    }

    @Operation(summary = "Get a scoped feature flag by key", description = "Returns a single flag for the API key's project, filtered to only the API key's environment.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Environment-scoped flag"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "404", description = "Flag not found in API key's project"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded")
    })
    @GetMapping("/flags/{key}")
    public ResponseEntity<FeatureFlagResponse> getScopedFlag(@PathVariable String key, HttpServletRequest request) {
        String projectId = (String) request.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) request.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) request.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }

        FeatureFlagEntity flag = featureFlagService.getFlagByKeyAndProject(key, projectId);
        if (flag == null) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }
        return new ResponseEntity<>(scopeFlagToEnvironment(flag, environment), HttpStatus.OK);
    }

    @Operation(summary = "List scoped remote configurations", description = "Returns all remote configs for the API key's project, filtered to only the API key's environment. Supports ETag / If-None-Match conditional requests.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Environment-scoped remote configs"),
            @ApiResponse(responseCode = "304", description = "Not Modified (ETag matched)"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded")
    })
    @GetMapping("/configs")
    public ResponseEntity<List<RemoteConfigResponse>> getScopedConfigs(HttpServletRequest request) {
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        String projectId = (String) request.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) request.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) request.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }

        List<RemoteConfigResponse> scopedConfigs = remoteConfigService.getAllByProjectId(projectId).stream()
                .map(config -> scopeConfigToEnvironment(config, environment))
                .toList();

        String etag = computeEtag("configs:" + projectId + ":" + environment.name() + ":" + scopedConfigs.hashCode());
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(scopedConfigs);
    }

    @Operation(summary = "Get a scoped remote configuration by key", description = "Returns a single remote config for the API key's project, filtered to only the API key's environment.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Environment-scoped remote config"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, or revoked X-API-KEY"),
            @ApiResponse(responseCode = "404", description = "Remote config not found in API key's project"),
            @ApiResponse(responseCode = "429", description = "SDK rate limit exceeded")
    })
    @GetMapping("/configs/{key}")
    public ResponseEntity<RemoteConfigResponse> getScopedConfig(@PathVariable String key, HttpServletRequest request) {
        String projectId = (String) request.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID);
        Environment environment = (Environment) request.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT);
        String apiKeyId = (String) request.getAttribute(ApiKeyFilter.ATTR_API_KEY_ID);

        if (evaluationAnalyticsService != null) {
            evaluationAnalyticsService.recordSdkActivity(projectId, apiKeyId);
        }

        RemoteConfigEntity config = remoteConfigService.getConfigByKeyAndProject(key, projectId);
        if (config == null) {
            throw new ResourceNotFoundException("Remote config not found: " + key);
        }
        return new ResponseEntity<>(scopeConfigToEnvironment(config, environment), HttpStatus.OK);
    }

    private FeatureFlagResponse scopeFlagToEnvironment(FeatureFlagEntity source, Environment environment) {
        List<EnvironmentConfig> filteredEnvs = source.getEnvironments() == null
                ? Collections.emptyList()
                : source.getEnvironments().stream()
                .filter(env -> environment.equals(env.getEnvironment()))
                .toList();

        return new FeatureFlagResponse(
                source.getId(),
                source.getKey(),
                source.getName(),
                source.getDescription(),
                source.getType(),
                source.getStatus(),
                source.getTags(),
                source.getProjectId(),
                filteredEnvs,
                source.getEvaluations(),
                source.getCreatedBy(),
                source.getUpdatedBy(),
                source.getCreatedAt(),
                source.getUpdatedAt()
        );
    }

    private RemoteConfigResponse scopeConfigToEnvironment(RemoteConfigEntity source, Environment environment) {
        List<EnvValue> filteredEnvs = source.getEnvironments() == null
                ? Collections.emptyList()
                : source.getEnvironments().stream()
                .filter(env -> environment.equals(env.getEnvironment()))
                .toList();

        return new RemoteConfigResponse(
                source.getId(),
                source.getKey(),
                source.getDescription(),
                source.getValueType(),
                source.getProjectId(),
                filteredEnvs,
                source.getCreatedBy(),
                source.getUpdatedBy(),
                source.getCreatedAt(),
                source.getUpdatedAt()
        );
    }

    private String computeEtag(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return "\"" + HexFormat.of().formatHex(hash, 0, 8) + "\"";
        } catch (Exception e) {
            return "\"" + Integer.toHexString(input.hashCode()) + "\"";
        }
    }
}
