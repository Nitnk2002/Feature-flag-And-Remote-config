package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.dto.request.RemoteConfigUpdateRequest;
import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import com.nitnk.FeFlagAndReConfig.enums.AuditAction;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.RemoteConfigRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class RemoteConfigService {

    private final RemoteConfigRepository remoteConfigRepository;
    private final AuditLogService auditLogService;
    private VersioningService versioningService;
    private FlagStreamService flagStreamService;
    private WebhookService webhookService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setVersioningService(VersioningService versioningService) {
        this.versioningService = versioningService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFlagStreamService(FlagStreamService flagStreamService) {
        this.flagStreamService = flagStreamService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWebhookService(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    public RemoteConfigService(RemoteConfigRepository remoteConfigRepository, AuditLogService auditLogService) {
        this.remoteConfigRepository = remoteConfigRepository;
        this.auditLogService = auditLogService;
    }

    public List<RemoteConfigEntity> getAllByProjectId(String projectId) {
        return remoteConfigRepository.findByProjectId(projectId);
    }

    public Page<RemoteConfigEntity> getAllByProjectId(String projectId, Pageable pageable) {
        return remoteConfigRepository.findByProjectId(projectId, pageable);
    }

    public long countByProjectId(String projectId) {
        return remoteConfigRepository.countByProjectId(projectId);
    }

    public RemoteConfigEntity getConfigByKeyAndProject(String key, String projectId) {
        return remoteConfigRepository.findByKeyAndProjectId(key, projectId);
    }

    public RemoteConfigEntity createRemoteConfig(RemoteConfigEntity config, String createdBy) {
        if (remoteConfigRepository.existsByKeyAndProjectId(config.getKey(), config.getProjectId())) {
            throw new DuplicateResourceException("Remote config with key '" + config.getKey() + "' already exists in this project");
        }
        config.setCreatedBy(createdBy);
        config.setUpdatedBy(createdBy);
        config.setCreatedAt(LocalDateTime.now());
        config.setUpdatedAt(LocalDateTime.now());
        RemoteConfigEntity saved = remoteConfigRepository.save(config);
        if (versioningService != null) {
            versioningService.recordConfigVersion(saved, createdBy, "Created remote config");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "config.created", saved.getKey(), createdBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.CONFIG_CREATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(createdBy);
        log.setTargetType("config");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        auditLogService.logAction(log);

        return saved;
    }

    public RemoteConfigEntity updateRemoteConfig(String key, String projectId, RemoteConfigUpdateRequest request, String updatedBy) {
        RemoteConfigEntity existing = remoteConfigRepository.findByKeyAndProjectId(key, projectId);
        if (existing == null) {
            throw new ResourceNotFoundException("Remote config not found: " + key);
        }

        if (request.getDescription() != null) {
            existing.setDescription(request.getDescription());
        }
        if (request.getValueType() != null) {
            existing.setValueType(request.getValueType());
        }
        if (request.getEnvironments() != null) {
            existing.setEnvironments(request.getEnvironments());
        }

        existing.setUpdatedBy(updatedBy);
        existing.setUpdatedAt(LocalDateTime.now());
        RemoteConfigEntity saved = remoteConfigRepository.save(existing);
        if (versioningService != null) {
            versioningService.recordConfigVersion(saved, updatedBy, "Updated remote config");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "config.updated", saved.getKey(), updatedBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.CONFIG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(updatedBy);
        log.setTargetType("config");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        auditLogService.logAction(log);

        return saved;
    }

    public RemoteConfigEntity updateRemoteConfig(RemoteConfigEntity config, String updatedBy) {
        RemoteConfigEntity existing = config.getId() != null
                ? remoteConfigRepository.findById(config.getId()).orElse(null)
                : null;
        if (existing != null) {
            config.setKey(existing.getKey());
            config.setProjectId(existing.getProjectId());
            config.setCreatedAt(existing.getCreatedAt());
            config.setCreatedBy(existing.getCreatedBy());
            if (config.getDescription() == null) config.setDescription(existing.getDescription());
            if (config.getValueType() == null) config.setValueType(existing.getValueType());
            if (config.getEnvironments() == null) config.setEnvironments(existing.getEnvironments());
        }
        config.setUpdatedBy(updatedBy);
        config.setUpdatedAt(LocalDateTime.now());
        RemoteConfigEntity saved = remoteConfigRepository.save(config);
        if (versioningService != null) {
            versioningService.recordConfigVersion(saved, updatedBy, "Updated remote config");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "config.updated", saved.getKey(), updatedBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.CONFIG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(updatedBy);
        log.setTargetType("config");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        auditLogService.logAction(log);

        return saved;
    }

    public java.util.List<com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity> getConfigVersions(String projectId, String key) {
        if (versioningService == null) {
            return java.util.Collections.emptyList();
        }
        return versioningService.listVersions(projectId, VersioningService.TYPE_CONFIG, key);
    }

    public RemoteConfigEntity rollbackConfig(String projectId, String key, int targetVersion, String actor) {
        if (versioningService == null) {
            throw new IllegalStateException("Versioning service is unavailable");
        }
        RemoteConfigEntity existing = remoteConfigRepository.findByKeyAndProjectId(key, projectId);
        if (existing == null) {
            throw new ResourceNotFoundException("Remote config not found: " + key);
        }
        RemoteConfigEntity snapshot = versioningService.readConfigSnapshot(projectId, key, targetVersion);
        existing.setDescription(snapshot.getDescription());
        existing.setValueType(snapshot.getValueType());
        existing.setEnvironments(snapshot.getEnvironments());
        existing.setUpdatedBy(actor);
        existing.setUpdatedAt(LocalDateTime.now());

        RemoteConfigEntity saved = remoteConfigRepository.save(existing);
        versioningService.recordConfigVersion(saved, actor, "Rolled back to v" + targetVersion);
        notifyRealtimeAndWebhooks(saved.getProjectId(), "config.rolled_back", saved.getKey(), actor);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.CONFIG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(actor);
        log.setTargetType("config");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        auditLogService.logAction(log);
        return saved;
    }

    public void deleteRemoteConfig(String id, String projectId) {
        if (id == null || id.isBlank() || projectId == null || projectId.isBlank()) {
            throw new IllegalArgumentException("Config ID and project ID must not be blank");
        }
        RemoteConfigEntity existing = remoteConfigRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Remote config not found: " + id));
        if (existing.getProjectId() == null || !existing.getProjectId().equals(projectId)) {
            throw new AccessDeniedException("Remote config does not belong to this project");
        }
        remoteConfigRepository.deleteByIdAndProjectId(id, projectId);
        notifyRealtimeAndWebhooks(projectId, "config.deleted", existing.getKey(), "system");
    }

    private void notifyRealtimeAndWebhooks(String projectId, String eventType, String resourceKey, String actor) {
        if (flagStreamService != null) {
            flagStreamService.broadcastUpdate(projectId, eventType, resourceKey);
        }
        if (webhookService != null) {
            webhookService.dispatchEventAsync(projectId, eventType, resourceKey, actor);
        }
    }
}
