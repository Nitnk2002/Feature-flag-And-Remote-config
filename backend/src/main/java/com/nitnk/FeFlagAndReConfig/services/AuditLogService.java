package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import com.nitnk.FeFlagAndReConfig.repository.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public List<AuditLogEntity> getLogsByProjectId(String projectId) {
        return auditLogRepository.findByProjectIdOrderByTimestampDesc(projectId);
    }

    public Page<AuditLogEntity> getLogsByProjectId(String projectId, Pageable pageable) {
        return auditLogRepository.findByProjectId(projectId, pageable);
    }

    public AuditLogEntity logAction(AuditLogEntity log) {
        log.setTimestamp(LocalDateTime.now());
        return auditLogRepository.save(log);
    }
}
