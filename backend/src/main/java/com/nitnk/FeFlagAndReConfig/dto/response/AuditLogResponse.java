package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import com.nitnk.FeFlagAndReConfig.enums.AuditAction;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditLogResponse {
    private String id;
    private AuditAction action;
    private String projectId;
    private String actorName;
    private String targetType;
    private String targetId;
    private String targetName;
    private Environment environment;
    private List<AuditLogEntity.Change> changes;
    private LocalDateTime timestamp;

    public static AuditLogResponse fromEntity(AuditLogEntity entity) {
        return new AuditLogResponse(
                entity.getId(),
                entity.getAction(),
                entity.getProjectId(),
                entity.getActorName(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getTargetName(),
                entity.getEnvironment(),
                entity.getChanges(),
                entity.getTimestamp()
        );
    }
}
