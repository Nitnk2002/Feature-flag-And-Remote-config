package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends MongoRepository<ApiKeyEntity, String> {
    ApiKeyEntity findByKeyHash(String keyHash);

    /**
     * Legacy fallback lookup for pre-Phase-6 plaintext keys during zero-downtime migration.
     */
    ApiKeyEntity findByKey(String key);

    List<ApiKeyEntity> findByProjectId(String projectId);
    Page<ApiKeyEntity> findByProjectId(String projectId, Pageable pageable);
    Optional<ApiKeyEntity> findByIdAndProjectId(String id, String projectId);
}
