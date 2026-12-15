package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.EvaluationReason;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Deterministic feature flag evaluation result")
public class FlagEvaluationResponse {
    @Schema(description = "Evaluated feature flag key", example = "new_dashboard")
    private String flagKey;

    @Schema(description = "Whether the flag is enabled for this user", example = "true")
    private boolean enabled;

    @Schema(description = "Served value (boolean, string, number, or JSON object)", example = "true")
    private Object value;

    @Schema(description = "Reason explaining which evaluation rule produced the result", example = "TARGETING_MATCH")
    private EvaluationReason reason;

    @Schema(description = "Environment resolved strictly from the authenticated SDK API key", example = "development")
    private Environment environment;
}
