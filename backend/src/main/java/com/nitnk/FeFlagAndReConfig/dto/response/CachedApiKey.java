package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Minimal non-secret payload cached in Redis for fast API key authentication.
 * Contains neither the raw API key nor its hash.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CachedApiKey {
    private String id;
    private String projectId;
    private Environment environment;
    private String type;
    private boolean revoked;

    public static CachedApiKey fromEntity(ApiKeyEntity entity) {
        return new CachedApiKey(
                entity.getId(),
                entity.getProjectId(),
                entity.getEnvironment(),
                entity.getType(),
                entity.isRevoked()
        );
    }
}
