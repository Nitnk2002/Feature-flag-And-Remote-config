package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EnvironmentConfig {
    @NotNull(message = "Environment is required")
    private Environment environment;

    private boolean enabled;

    /**
     * Optional deterministic rollout percentage (0-100). Null means rollout is not configured.
     */
    @Min(value = 0, message = "Rollout percentage must be between 0 and 100")
    @Max(value = 100, message = "Rollout percentage must be between 0 and 100")
    private Integer rolloutPercentage;

    @Valid
    private List<TargetingRule> rules;

    private List<String> targetedUserIds;
    private long evaluations = 0;

    /**
     * Default value returned when the flag is enabled and neither targeting nor rollout decides the outcome.
     */
    private Object defaultValue;

    /**
     * Optional scheduled activation/deactivation timestamps (UTC/server time).
     */
    private LocalDateTime scheduledEnableAt;
    private LocalDateTime scheduledDisableAt;

    /**
     * Optional prerequisite flag keys that must evaluate to enabled=true before this flag can be enabled.
     */
    private List<String> prerequisiteFlagKeys;

    /**
     * Optional reusable user segment keys (defined per project) attached to this environment config.
     */
    private List<String> segmentKeys;

    public EnvironmentConfig(
            Environment environment,
            boolean enabled,
            Integer rolloutPercentage,
            List<TargetingRule> rules,
            List<String> targetedUserIds,
            long evaluations) {
        this(environment, enabled, rolloutPercentage, rules, targetedUserIds, evaluations, null, null, null, null, null);
    }

    public EnvironmentConfig(
            Environment environment,
            boolean enabled,
            Integer rolloutPercentage,
            List<TargetingRule> rules,
            List<String> targetedUserIds,
            long evaluations,
            Object defaultValue) {
        this(environment, enabled, rolloutPercentage, rules, targetedUserIds, evaluations, defaultValue, null, null, null, null);
    }
}
