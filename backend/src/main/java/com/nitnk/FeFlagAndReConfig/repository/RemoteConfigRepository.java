package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RemoteConfigRepository extends MongoRepository<RemoteConfigEntity, String> {

    RemoteConfigEntity findByKeyAndProjectId(String key, String projectId);
    List<RemoteConfigEntity> findByProjectId(String projectId);
    Page<RemoteConfigEntity> findByProjectId(String projectId, Pageable pageable);
    long countByProjectId(String projectId);
    boolean existsByKeyAndProjectId(String key, String projectId);
    long deleteByIdAndProjectId(String id, String projectId);
}
