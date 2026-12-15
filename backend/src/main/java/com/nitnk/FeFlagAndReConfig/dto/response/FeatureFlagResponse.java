package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.enums.FlagStatus;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class FeatureFlagResponse {
    private String id;
    private String key;
    private String name;
    private String description;
    private FlagType type;
    private FlagStatus status;
    private List<String> tags;
    private String projectId;
    private List<EnvironmentConfig> environments;
    private long evaluations;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static FeatureFlagResponse fromEntity(FeatureFlagEntity entity) {
        return new FeatureFlagResponse(
                entity.getId(),
                entity.getKey(),
                entity.getName(),
                entity.getDescription(),
                entity.getType(),
                entity.getStatus(),
                entity.getTags(),
                entity.getProjectId(),
                entity.getEnvironments(),
                entity.getEvaluations(),
                entity.getCreatedBy(),
                entity.getUpdatedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
