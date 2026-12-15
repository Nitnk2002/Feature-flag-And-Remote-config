package com.nitnk.FeFlagAndReConfig.entity;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "api_keys")
@CompoundIndex(name = "project_apikey_created_idx", def = "{'projectId': 1, 'createdAt': -1, '_id': -1}")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApiKeyEntity {
    @Id
    private String id;
    private String name;

    /**
     * SHA-256 hex hash of the raw API key. Raw keys are never persisted for newly created keys.
     */
    @Indexed(unique = true, sparse = true)
    private String keyHash;

    /**
     * Non-secret identifying prefix (e.g. "ff_prod_aB3d") shown in the dashboard.
     */
    private String keyPrefix;

    /**
     * Legacy plaintext field retained ONLY for zero-downtime migration of pre-Phase-6 documents.
     * Always null for newly created, rotated, or migrated keys.
     */
    @Indexed(unique = true, sparse = true)
    private String key;

    // Indexed as leading prefix of project_apikey_created_idx
    private String projectId;

    private Environment environment;
    private String type; // "client" or "server"
    private boolean revoked;
    private LocalDateTime revokedAt;
    private LocalDateTime lastUsed;
    private String createdBy;

    @CreatedDate
    private LocalDateTime createdAt;
}
