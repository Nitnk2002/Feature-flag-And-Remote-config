package com.nitnk.FeFlagAndReConfig.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Deterministic feature flag evaluation request payload for SDK clients")
public class FlagEvaluationRequest {
    @NotBlank(message = "userId is required")
    @Size(max = 200, message = "userId must not exceed 200 characters")
    @Schema(description = "Stable user identifier used for targeting and deterministic percentage rollout bucketing", example = "user-123", requiredMode = Schema.RequiredMode.REQUIRED)
    private String userId;

    @Schema(description = "Optional user attributes evaluated against targeting rules (never cached in Redis or logged)", example = "{\"country\":\"IN\",\"plan\":\"premium\",\"role\":\"admin\"}")
    private Map<String, Object> attributes;
}
