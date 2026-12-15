package com.nitnk.FeFlagAndReConfig.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "segments")
@CompoundIndex(name = "idx_segment_project_key", def = "{'projectId': 1, 'key': 1}", unique = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SegmentEntity {
    @Id
    private String id;
    private String projectId;
    private String key;
    private String name;
    private String description;
    private List<String> includedUserIds;
    private List<TargetingRule> rules;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
