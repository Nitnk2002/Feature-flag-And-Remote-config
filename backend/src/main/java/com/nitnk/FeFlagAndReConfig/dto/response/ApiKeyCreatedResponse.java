package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Returned ONLY once upon API key creation or rotation so the caller can copy the raw key.
 * Subsequent GET /api-keys calls return ApiKeyResponse with a masked preview only.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApiKeyCreatedResponse {
    private static final String SAVE_NOTICE =
            "Save this API key securely now. For your security, it cannot be retrieved again.";

    private String id;
    private String name;
    private String key;
    private String keyPreview;
    private String projectId;
    private Environment environment;
    private String type;
    private String createdBy;
    private LocalDateTime createdAt;
    private String notice;

    public static ApiKeyCreatedResponse fromEntity(ApiKeyEntity entity, String rawKey) {
        String preview = entity.getKeyPrefix() != null && !entity.getKeyPrefix().isBlank()
                ? entity.getKeyPrefix() + "****"
                : ApiKeyResponse.maskKey(rawKey);
        return new ApiKeyCreatedResponse(
                entity.getId(),
                entity.getName(),
                rawKey,
                preview,
                entity.getProjectId(),
                entity.getEnvironment(),
                entity.getType(),
                entity.getCreatedBy(),
                entity.getCreatedAt(),
                SAVE_NOTICE
        );
    }
}
