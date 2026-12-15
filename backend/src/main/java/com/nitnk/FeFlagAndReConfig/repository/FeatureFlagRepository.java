package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.enums.FlagStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface FeatureFlagRepository extends MongoRepository<FeatureFlagEntity, String> {

    FeatureFlagEntity findByKeyAndProjectId(String key, String projectId);
    List<FeatureFlagEntity> findByProjectId(String projectId);
    Page<FeatureFlagEntity> findByProjectId(String projectId, Pageable pageable);
    long countByProjectId(String projectId);
    long countByProjectIdAndStatus(String projectId, FlagStatus status);
    boolean existsByKeyAndProjectId(String key, String projectId);
    long deleteByKeyAndProjectId(String key, String projectId);
}
