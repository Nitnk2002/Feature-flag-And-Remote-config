package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.ConfigValueType;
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

@Document(collection = "remote_configs")
@CompoundIndexes({
        @CompoundIndex(name = "project_config_key_unique_idx", def = "{'projectId': 1, 'key': 1}", unique = true),
        @CompoundIndex(name = "project_config_created_idx", def = "{'projectId': 1, 'createdAt': -1, '_id': -1}")
})
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RemoteConfigEntity {

    @Id
    private String id;
    private String key;
    private String description;
    private ConfigValueType valueType;
    private String projectId; // Links to ProjectEntity

    private List<EnvValue> environments;

    private String createdBy;
    private String updatedBy;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
