package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApiKeyResponse {
    private String id;
    private String name;
    private String keyPreview;
    private String projectId;
    private Environment environment;
    private String type;
    private LocalDateTime lastUsed;
    private String createdBy;
    private LocalDateTime createdAt;

    public static ApiKeyResponse fromEntity(ApiKeyEntity entity) {
        String preview = entity.getKeyPrefix() != null && !entity.getKeyPrefix().isBlank()
                ? entity.getKeyPrefix() + "****"
                : maskKey(entity.getKey());
        return new ApiKeyResponse(
                entity.getId(),
                entity.getName(),
                preview,
                entity.getProjectId(),
                entity.getEnvironment(),
                entity.getType(),
                entity.getLastUsed(),
                entity.getCreatedBy(),
                entity.getCreatedAt()
        );
    }

    public static String maskKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return "****";
        }
        int visible = Math.min(6, rawKey.length());
        return rawKey.substring(0, visible) + "****";
    }
}
