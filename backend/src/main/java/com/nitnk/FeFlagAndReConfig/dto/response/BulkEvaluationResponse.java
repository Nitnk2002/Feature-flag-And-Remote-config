package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class BulkEvaluationResponse {
    private Environment environment;
    private String userId;
    private Instant evaluatedAt;
    private Map<String, FlagEvaluationResponse> flags;
    private Map<String, Object> configs;
}
