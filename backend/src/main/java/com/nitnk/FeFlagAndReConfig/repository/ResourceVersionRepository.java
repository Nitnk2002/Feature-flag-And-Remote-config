package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ResourceVersionRepository extends MongoRepository<ResourceVersionEntity, String> {
    List<ResourceVersionEntity> findByProjectIdAndResourceTypeAndResourceKeyOrderByVersionDesc(
            String projectId, String resourceType, String resourceKey);

    Optional<ResourceVersionEntity> findByProjectIdAndResourceTypeAndResourceKeyAndVersion(
            String projectId, String resourceType, String resourceKey, int version);

    Optional<ResourceVersionEntity> findFirstByProjectIdAndResourceTypeAndResourceKeyOrderByVersionDesc(
            String projectId, String resourceType, String resourceKey);
}
