package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.FlagStatus;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "feature_flags")
@CompoundIndexes({
        @CompoundIndex(name = "project_flag_key_unique_idx", def = "{'projectId': 1, 'key': 1}", unique = true),
        @CompoundIndex(name = "project_flag_status_idx", def = "{'projectId': 1, 'status': 1}"),
        @CompoundIndex(name = "project_flag_created_idx", def = "{'projectId': 1, 'createdAt': -1, '_id': -1}")
})
@Data
@AllArgsConstructor
@NoArgsConstructor
public class FeatureFlagEntity {

    @Id
    private String id;
    private String key;
    private String name;
    private String description;
    private FlagType type;
    private FlagStatus status;
    private List<String> tags;
    private String projectId; // Links to ProjectEntity

    private List<EnvironmentConfig> environments;
    private long evaluations;

    private String createdBy;
    private String updatedBy;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
