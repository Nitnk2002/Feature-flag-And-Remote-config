package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.SegmentEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SegmentRepository extends MongoRepository<SegmentEntity, String> {
    List<SegmentEntity> findByProjectIdOrderByCreatedAtDesc(String projectId);
    Optional<SegmentEntity> findByProjectIdAndKey(String projectId, String key);
    boolean existsByProjectIdAndKey(String projectId, String key);
}
