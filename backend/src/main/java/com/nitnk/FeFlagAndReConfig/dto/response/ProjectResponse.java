package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProjectResponse {
    private String id;
    private String orgId;
    private String name;
    private String slug;
    private String description;
    private List<Environment> environments;
    private int flagCount;
    private int configCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ProjectResponse fromEntity(ProjectEntity entity) {
        return new ProjectResponse(
                entity.getId(),
                entity.getOrgId(),
                entity.getName(),
                entity.getSlug(),
                entity.getDescription(),
                entity.getEnvironments(),
                entity.getFlagCount(),
                entity.getConfigCount(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
