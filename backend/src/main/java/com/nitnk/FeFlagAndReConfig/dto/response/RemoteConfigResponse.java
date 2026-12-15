package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.EnvValue;
import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RemoteConfigResponse {
    private String id;
    private String key;
    private String description;
    private ConfigValueType valueType;
    private String projectId;
    private List<EnvValue> environments;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static RemoteConfigResponse fromEntity(RemoteConfigEntity entity) {
        return new RemoteConfigResponse(
                entity.getId(),
                entity.getKey(),
                entity.getDescription(),
                entity.getValueType(),
                entity.getProjectId(),
                entity.getEnvironments(),
                entity.getCreatedBy(),
                entity.getUpdatedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
