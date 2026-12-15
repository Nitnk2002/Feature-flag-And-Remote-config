package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AuditLogRepository extends MongoRepository<AuditLogEntity, String> {
    List<AuditLogEntity> findByProjectIdOrderByTimestampDesc(String projectId);
    Page<AuditLogEntity> findByProjectId(String projectId, Pageable pageable);
}
