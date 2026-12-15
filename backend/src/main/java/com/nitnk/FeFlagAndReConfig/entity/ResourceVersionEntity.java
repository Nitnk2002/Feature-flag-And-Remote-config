package com.nitnk.FeFlagAndReConfig.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "resource_versions")
@CompoundIndex(
        name = "project_type_key_version_idx",
        def = "{'projectId': 1, 'resourceType': 1, 'resourceKey': 1, 'version': -1}",
        unique = true
)
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ResourceVersionEntity {
    @Id
    private String id;
    private String projectId;
    private String resourceType; // "flag" | "config"
    private String resourceKey;
    private int version;
    private String snapshotJson;
    private String changedBy;
    private String changeSummary;

    @CreatedDate
    private LocalDateTime createdAt;
}
