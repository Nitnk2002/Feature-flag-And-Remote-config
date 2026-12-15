package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.SegmentEntity;
import com.nitnk.FeFlagAndReConfig.entity.TargetingCondition;
import com.nitnk.FeFlagAndReConfig.entity.TargetingRule;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.EvaluationReason;
import com.nitnk.FeFlagAndReConfig.enums.MatchType;
import com.nitnk.FeFlagAndReConfig.enums.TargetingOperator;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Deterministic, read-only feature flag evaluation engine.
 *
 * Evaluation precedence:
 * 1. Validate project, environment, flagKey, and userId.
 * 2. Load environment-specific flag config (Redis flag-config cache -> MongoDB fallback).
 * 3. If flag or environment config is missing -> FLAG_NOT_FOUND (enabled=false, value=false).
 * 4. If flag is disabled in this environment -> FLAG_DISABLED (enabled=false, value=false).
 * 5. Evaluate explicit targetedUserIds and attribute-based targeting rules -> TARGETING_MATCH.
 * 6. If rolloutPercentage is configured (0-100) -> deterministic SHA-256 bucket in [0, 99] -> PERCENTAGE_ROLLOUT.
 * 7. Otherwise return configured defaultValue (or true when enabled with no rules/rollout) -> DEFAULT.
 */
@Service
@Slf4j
public class FlagEvaluationService {

    public static final String FLAG_CACHE_PREFIX = "FLAG-CFG:";
    public static final long FLAG_CACHE_TTL_SECONDS = 300L;

    private final FeatureFlagRepository featureFlagRepository;
    private final RedisService redisService;
    private SegmentService segmentService;
    private MeterRegistry meterRegistry;

    @Autowired(required = false)
    public void setSegmentService(SegmentService segmentService) {
        this.segmentService = segmentService;
    }

    @Autowired(required = false)
    public void setMeterRegistry(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public FlagEvaluationService(FeatureFlagRepository featureFlagRepository, RedisService redisService) {
        this.featureFlagRepository = featureFlagRepository;
        this.redisService = redisService;
    }

    public static String cacheKey(String projectId, Environment environment, String flagKey) {
        return FLAG_CACHE_PREFIX + projectId + ":" + environment.name() + ":" + flagKey;
    }

    public FlagEvaluationResponse evaluate(
            String projectId,
            Environment environment,
            String flagKey,
            FlagEvaluationRequest request) {
        Timer.Sample sample = meterRegistry != null ? Timer.start(meterRegistry) : null;
        FlagEvaluationResponse response = evaluateInternal(projectId, environment, flagKey, request, new HashSet<>());
        if (meterRegistry != null && response != null) {
            String envTag = environment != null ? environment.getValue() : "unknown";
            String reasonTag = response.getReason() != null ? response.getReason().getValue() : "UNKNOWN";
            meterRegistry.counter(
                    "flagflow.evaluations.total",
                    "environment", envTag,
                    "reason", reasonTag,
                    "enabled", String.valueOf(response.isEnabled())
            ).increment();
            if (sample != null) {
                sample.stop(Timer.builder("flagflow.evaluations.latency")
                        .description("Feature flag evaluation latency")
                        .tag("environment", envTag)
                        .register(meterRegistry));
            }
        }
        return response;
    }

    private FlagEvaluationResponse evaluateInternal(
            String projectId,
            Environment environment,
            String flagKey,
            FlagEvaluationRequest request,
            Set<String> visitedFlags) {

        if (projectId == null || projectId.isBlank()) {
            throw new IllegalArgumentException("Project ID is required");
        }
        if (environment == null) {
            throw new IllegalArgumentException("Environment is required");
        }
        if (flagKey == null || flagKey.isBlank()) {
            throw new IllegalArgumentException("Flag key is required");
        }
        if (request == null || request.getUserId() == null || request.getUserId().isBlank()) {
            throw new IllegalArgumentException("userId is required");
        }

        String normalizedFlagKey = flagKey.trim();
        if (!visitedFlags.add(normalizedFlagKey)) {
            // Cycle detected in flag prerequisites -> fail safely
            return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.PREREQUISITE_FAILED, environment);
        }

        String userId = request.getUserId().trim();
        Map<String, Object> attributes = request.getAttributes() != null
                ? request.getAttributes()
                : Collections.emptyMap();

        EnvironmentConfig envConfig = loadEnvironmentConfig(projectId, environment, normalizedFlagKey);
        if (envConfig == null) {
            return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.FLAG_NOT_FOUND, environment);
        }

        if (!envConfig.isEnabled()) {
            return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.FLAG_DISABLED, environment);
        }

        // Scheduled rollout window check
        LocalDateTime now = LocalDateTime.now();
        if (envConfig.getScheduledEnableAt() != null && now.isBefore(envConfig.getScheduledEnableAt())) {
            return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.SCHEDULE_INACTIVE, environment);
        }
        if (envConfig.getScheduledDisableAt() != null && !now.isBefore(envConfig.getScheduledDisableAt())) {
            return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.SCHEDULE_INACTIVE, environment);
        }

        // Flag prerequisites / dependencies check (cycle-safe)
        if (envConfig.getPrerequisiteFlagKeys() != null && !envConfig.getPrerequisiteFlagKeys().isEmpty()) {
            for (String prereqKey : envConfig.getPrerequisiteFlagKeys()) {
                if (prereqKey == null || prereqKey.isBlank()) continue;
                FlagEvaluationResponse prereqResult = evaluateInternal(
                        projectId, environment, prereqKey.trim(), request, new HashSet<>(visitedFlags));
                if (!prereqResult.isEnabled()) {
                    return new FlagEvaluationResponse(normalizedFlagKey, false, false, EvaluationReason.PREREQUISITE_FAILED, environment);
                }
            }
        }

        // 1. Explicit user ID targeting
        if (envConfig.getTargetedUserIds() != null && envConfig.getTargetedUserIds().contains(userId)) {
            return new FlagEvaluationResponse(normalizedFlagKey, true, true, EvaluationReason.TARGETING_MATCH, environment);
        }

        // 1b. Reusable user segments
        if (segmentService != null && envConfig.getSegmentKeys() != null && !envConfig.getSegmentKeys().isEmpty()) {
            for (String segKey : envConfig.getSegmentKeys()) {
                if (segKey == null || segKey.isBlank()) continue;
                Optional<SegmentEntity> segOpt = segmentService.findByProjectIdAndKey(projectId, segKey);
                if (segOpt.isPresent() && matchesSegment(segOpt.get(), userId, attributes)) {
                    return new FlagEvaluationResponse(normalizedFlagKey, true, true, EvaluationReason.TARGETING_MATCH, environment);
                }
            }
        }

        // 2. Attribute-based targeting rules
        if (envConfig.getRules() != null) {
            for (TargetingRule rule : envConfig.getRules()) {
                if (rule != null && matchesRule(rule, attributes)) {
                    Object served = rule.getServe() != null ? rule.getServe() : true;
                    boolean enabled = served instanceof Boolean b ? b : true;
                    return new FlagEvaluationResponse(normalizedFlagKey, enabled, served, EvaluationReason.TARGETING_MATCH, environment);
                }
            }
        }

        // 3. Deterministic percentage rollout
        Integer rolloutPercentage = envConfig.getRolloutPercentage();
        if (rolloutPercentage != null) {
            validateRolloutPercentage(rolloutPercentage);
            boolean inRollout;
            if (rolloutPercentage == 0) {
                inRollout = false;
            } else if (rolloutPercentage == 100) {
                inRollout = true;
            } else {
                int bucket = computeDeterministicBucket(projectId, environment, normalizedFlagKey, userId);
                inRollout = bucket < rolloutPercentage;
            }
            return new FlagEvaluationResponse(normalizedFlagKey, inRollout, inRollout, EvaluationReason.PERCENTAGE_ROLLOUT, environment);
        }

        // 4. Configured default value
        Object defaultVal = envConfig.getDefaultValue() != null ? envConfig.getDefaultValue() : true;
        boolean defaultEnabled = defaultVal instanceof Boolean b ? b : true;
        return new FlagEvaluationResponse(normalizedFlagKey, defaultEnabled, defaultVal, EvaluationReason.DEFAULT, environment);
    }

    /**
     * Deterministically maps (projectId, environment, flagKey, userId) to a stable bucket in [0, 99]
     * using SHA-256. Never uses random number generators or raw API keys.
     */
    public int computeDeterministicBucket(String projectId, Environment environment, String flagKey, String userId) {
        String canonical = projectId + ":" + environment.name() + ":" + flagKey + ":" + userId;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            long unsignedInt = Integer.toUnsignedLong(ByteBuffer.wrap(hash, 0, 4).getInt());
            return (int) (unsignedInt % 100);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public boolean matchesRule(TargetingRule rule, Map<String, Object> attributes) {
        List<TargetingCondition> conditions = resolveConditions(rule);
        if (conditions.isEmpty()) {
            return false;
        }
        MatchType matchType = rule.getMatchType() != null ? rule.getMatchType() : MatchType.ALL;
        if (matchType == MatchType.ANY) {
            for (TargetingCondition condition : conditions) {
                if (matchesCondition(condition, attributes)) {
                    return true;
                }
            }
            return false;
        } else {
            for (TargetingCondition condition : conditions) {
                if (!matchesCondition(condition, attributes)) {
                    return false;
                }
            }
            return true;
        }
    }

    private List<TargetingCondition> resolveConditions(TargetingRule rule) {
        if (rule.getConditions() != null && !rule.getConditions().isEmpty()) {
            return rule.getConditions();
        }
        // Backwards compatibility with legacy single-condition fields on TargetingRule
        if (rule.getAttribute() != null && !rule.getAttribute().isBlank() && rule.getOperator() != null) {
            TargetingOperator op = TargetingOperator.fromValue(rule.getOperator());
            return List.of(new TargetingCondition(rule.getAttribute(), op, rule.getValue()));
        }
        return Collections.emptyList();
    }

    private boolean matchesCondition(TargetingCondition condition, Map<String, Object> attributes) {
        if (condition == null || condition.getAttribute() == null || condition.getOperator() == null) {
            throw new IllegalArgumentException("Targeting condition requires attribute and operator");
        }
        String attrName = condition.getAttribute();
        TargetingOperator operator = condition.getOperator();
        boolean hasKey = attributes != null && attributes.containsKey(attrName);
        Object actualValue = hasKey ? attributes.get(attrName) : null;

        return switch (operator) {
            case EXISTS -> hasKey && actualValue != null && !(actualValue instanceof String s && s.isBlank());
            case NOT_EXISTS -> !hasKey || actualValue == null || (actualValue instanceof String s && s.isBlank());
            case EQUALS -> actualValue != null && valuesEqual(actualValue, condition.getValue());
            case NOT_EQUALS -> actualValue != null && !valuesEqual(actualValue, condition.getValue());
            case IN -> actualValue != null && isValueInList(actualValue, condition.getValue());
            case NOT_IN -> actualValue != null && !isValueInList(actualValue, condition.getValue());
        };
    }

    /**
     * Safe, deterministic value comparison without reflection or script execution.
     * Numbers are compared numerically via BigDecimal when both are numeric; otherwise compared as trimmed strings.
     */
    private boolean valuesEqual(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return false;
        }
        if (actual instanceof Number && expected instanceof Number) {
            if (isNonFinite(actual) || isNonFinite(expected)) {
                return false;
            }
            return new java.math.BigDecimal(actual.toString())
                    .compareTo(new java.math.BigDecimal(expected.toString())) == 0;
        }
        return String.valueOf(actual).equals(String.valueOf(expected));
    }

    private boolean isNonFinite(Object number) {
        return (number instanceof Double d && (d.isNaN() || d.isInfinite()))
                || (number instanceof Float f && (f.isNaN() || f.isInfinite()));
    }

    private boolean isValueInList(Object actual, Object expectedList) {
        if (expectedList == null) {
            return false;
        }
        if (expectedList instanceof Collection<?> collection) {
            for (Object item : collection) {
                if (valuesEqual(actual, item)) {
                    return true;
                }
            }
            return false;
        }
        if (expectedList instanceof String csv) {
            for (String part : csv.split(",")) {
                if (valuesEqual(actual, part.trim())) {
                    return true;
                }
            }
            return false;
        }
        return valuesEqual(actual, expectedList);
    }

    private void validateRolloutPercentage(int rolloutPercentage) {
        if (rolloutPercentage < 0 || rolloutPercentage > 100) {
            throw new IllegalArgumentException("Rollout percentage must be between 0 and 100");
        }
    }

    private boolean matchesSegment(SegmentEntity segment, String userId, Map<String, Object> attributes) {
        if (segment.getIncludedUserIds() != null && segment.getIncludedUserIds().contains(userId)) {
            return true;
        }
        if (segment.getRules() != null) {
            for (TargetingRule rule : segment.getRules()) {
                if (rule != null && matchesRule(rule, attributes)) {
                    return true;
                }
            }
        }
        return false;
    }

    private EnvironmentConfig loadEnvironmentConfig(String projectId, Environment environment, String flagKey) {
        String key = cacheKey(projectId, environment, flagKey);
        EnvironmentConfig cached = redisService.get(key, EnvironmentConfig.class);
        if (cached != null) {
            if (meterRegistry != null) {
                meterRegistry.counter("flagflow.cache.hits", "cache", "flag_config").increment();
            }
            return cached;
        }
        if (meterRegistry != null) {
            meterRegistry.counter("flagflow.cache.misses", "cache", "flag_config").increment();
        }

        FeatureFlagEntity flag = featureFlagRepository.findByKeyAndProjectId(flagKey, projectId);
        if (flag == null || flag.getEnvironments() == null) {
            return null;
        }

        for (EnvironmentConfig envConfig : flag.getEnvironments()) {
            if (envConfig != null && environment.equals(envConfig.getEnvironment())) {
                redisService.set(key, envConfig, FLAG_CACHE_TTL_SECONDS);
                return envConfig;
            }
        }
        return null;
    }
}
