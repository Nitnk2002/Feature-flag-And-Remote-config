package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.AuditAction;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "audit_logs")
@CompoundIndex(name = "project_timestamp_idx", def = "{'projectId': 1, 'timestamp': -1, '_id': -1}")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditLogEntity {

    @Id
    private String id;
    private AuditAction action;
    private String projectId;

    // Actor details
    private String actorId;
    private String actorName;
    private String actorEmail;

    // Target details
    private String targetType; // "flag", "config", "api_key", "member"
    private String targetId;
    private String targetName;

    private Environment environment;

    // Changes
    private List<Change> changes;

    @CreatedDate
    private LocalDateTime timestamp;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Change {
        private String field;
        private String from;
        private String to;
    }
}
