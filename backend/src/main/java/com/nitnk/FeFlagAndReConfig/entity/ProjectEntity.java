package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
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

@Document(collection = "projects")
@CompoundIndexes({
        @CompoundIndex(name = "org_slug_unique_idx", def = "{'orgId': 1, 'slug': 1}", unique = true),
        @CompoundIndex(name = "project_org_created_idx", def = "{'orgId': 1, 'createdAt': -1, '_id': -1}")
})
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProjectEntity {
    @Id
    private String id;
    private String orgId;
    private String name;
    private String slug;
    private String description;

    private List<Environment> environments;
    private int flagCount;
    private int configCount;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
