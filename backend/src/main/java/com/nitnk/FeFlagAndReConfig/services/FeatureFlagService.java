package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.dto.request.FeatureFlagUpdateRequest;
import com.nitnk.FeFlagAndReConfig.entity.AuditLogEntity;
import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.TargetingRule;
import com.nitnk.FeFlagAndReConfig.enums.AuditAction;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.FlagStatus;
import com.nitnk.FeFlagAndReConfig.enums.TargetingOperator;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class FeatureFlagService {

    private final FeatureFlagRepository featureFlagRepository;
    private final AuditLogService auditLogService;
    private final RedisService redisService;
    private VersioningService versioningService;
    private FlagStreamService flagStreamService;
    private WebhookService webhookService;

    @Autowired(required = false)
    public void setVersioningService(VersioningService versioningService) {
        this.versioningService = versioningService;
    }

    @Autowired(required = false)
    public void setFlagStreamService(FlagStreamService flagStreamService) {
        this.flagStreamService = flagStreamService;
    }

    @Autowired(required = false)
    public void setWebhookService(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @Autowired
    public FeatureFlagService(
            FeatureFlagRepository featureFlagRepository,
            AuditLogService auditLogService,
            RedisService redisService) {
        this.featureFlagRepository = featureFlagRepository;
        this.auditLogService = auditLogService;
        this.redisService = redisService;
    }

    public FeatureFlagService(FeatureFlagRepository featureFlagRepository, AuditLogService auditLogService) {
        this(featureFlagRepository, auditLogService, null);
    }

    public List<FeatureFlagEntity> getAllByProjectId(String projectId) {
        return featureFlagRepository.findByProjectId(projectId);
    }

    public Page<FeatureFlagEntity> getAllByProjectId(String projectId, Pageable pageable) {
        return featureFlagRepository.findByProjectId(projectId, pageable);
    }

    public long countByProjectId(String projectId) {
        return featureFlagRepository.countByProjectId(projectId);
    }

    public long countActiveByProjectId(String projectId) {
        return featureFlagRepository.countByProjectIdAndStatus(projectId, FlagStatus.ENABLED);
    }

    public FeatureFlagEntity getFlagByKeyAndProject(String key, String projectId) {
        return featureFlagRepository.findByKeyAndProjectId(key, projectId);
    }

    public FeatureFlagEntity createFeatureFlag(FeatureFlagEntity flag, String createdBy) {
        if (featureFlagRepository.existsByKeyAndProjectId(flag.getKey(), flag.getProjectId())) {
            throw new DuplicateResourceException("Feature flag with key '" + flag.getKey() + "' already exists in this project");
        }
        validateEnvironments(flag.getEnvironments());
        flag.setCreatedBy(createdBy);
        flag.setUpdatedBy(createdBy);
        flag.setCreatedAt(LocalDateTime.now());
        flag.setUpdatedAt(LocalDateTime.now());
        flag.setEvaluations(0);
        flag.setStatus(computeStatus(flag.getEnvironments()));

        FeatureFlagEntity saved = featureFlagRepository.save(flag);
        evictFlagCache(saved.getProjectId(), saved.getKey());
        if (versioningService != null) {
            versioningService.recordFlagVersion(saved, createdBy, "Created feature flag");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "flag.created", saved.getKey(), createdBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.FLAG_CREATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(createdBy);
        log.setTargetType("flag");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        auditLogService.logAction(log);

        return saved;
    }

    public FeatureFlagEntity updateFeatureFlag(String key, String projectId, FeatureFlagUpdateRequest request, String updatedBy) {
        FeatureFlagEntity existing = featureFlagRepository.findByKeyAndProjectId(key, projectId);
        if (existing == null) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }

        List<AuditLogEntity.Change> changes = new ArrayList<>();

        if (request.getName() != null && !Objects.equals(existing.getName(), request.getName())) {
            changes.add(new AuditLogEntity.Change("name", existing.getName(), request.getName()));
            existing.setName(request.getName());
        }
        if (request.getDescription() != null && !Objects.equals(existing.getDescription(), request.getDescription())) {
            changes.add(new AuditLogEntity.Change("description", existing.getDescription(), request.getDescription()));
            existing.setDescription(request.getDescription());
        }
        if (request.getType() != null) {
            existing.setType(request.getType());
        }
        if (request.getTags() != null) {
            existing.setTags(request.getTags());
        }
        if (request.getEnvironments() != null) {
            validateEnvironments(request.getEnvironments());
            recordEnvironmentChanges(existing.getEnvironments(), request.getEnvironments(), changes);
            existing.setEnvironments(request.getEnvironments());
        }

        existing.setStatus(computeStatus(existing.getEnvironments()));
        existing.setUpdatedBy(updatedBy);
        existing.setUpdatedAt(LocalDateTime.now());

        FeatureFlagEntity saved = featureFlagRepository.save(existing);
        evictFlagCache(saved.getProjectId(), saved.getKey());
        if (versioningService != null) {
            versioningService.recordFlagVersion(saved, updatedBy, "Updated feature flag");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "flag.updated", saved.getKey(), updatedBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.FLAG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(updatedBy);
        log.setTargetType("flag");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        log.setChanges(changes);
        auditLogService.logAction(log);

        return saved;
    }

    public FeatureFlagEntity updateFeatureFlag(FeatureFlagEntity flag, String updatedBy) {
        FeatureFlagEntity existing = flag.getId() != null
                ? featureFlagRepository.findById(flag.getId()).orElse(null)
                : null;
        List<AuditLogEntity.Change> changes = new ArrayList<>();

        if (existing != null) {
            if (flag.getDescription() != null && !Objects.equals(existing.getDescription(), flag.getDescription())) {
                changes.add(new AuditLogEntity.Change("description", existing.getDescription(), flag.getDescription()));
            }
            if (flag.getName() != null && !Objects.equals(existing.getName(), flag.getName())) {
                changes.add(new AuditLogEntity.Change("name", existing.getName(), flag.getName()));
            }
            recordEnvironmentChanges(existing.getEnvironments(), flag.getEnvironments(), changes);

            // Preserve immutable identity, metrics, and creation metadata
            flag.setKey(existing.getKey());
            flag.setProjectId(existing.getProjectId());
            flag.setCreatedAt(existing.getCreatedAt());
            flag.setCreatedBy(existing.getCreatedBy());
            flag.setEvaluations(existing.getEvaluations());
            if (flag.getName() == null) flag.setName(existing.getName());
            if (flag.getDescription() == null) flag.setDescription(existing.getDescription());
            if (flag.getType() == null) flag.setType(existing.getType());
            if (flag.getTags() == null) flag.setTags(existing.getTags());
            if (flag.getEnvironments() == null) flag.setEnvironments(existing.getEnvironments());
        }

        validateEnvironments(flag.getEnvironments());
        flag.setStatus(computeStatus(flag.getEnvironments()));
        flag.setUpdatedBy(updatedBy);
        flag.setUpdatedAt(LocalDateTime.now());
        FeatureFlagEntity saved = featureFlagRepository.save(flag);
        evictFlagCache(saved.getProjectId(), saved.getKey());
        if (versioningService != null) {
            versioningService.recordFlagVersion(saved, updatedBy, "Updated feature flag");
        }
        notifyRealtimeAndWebhooks(saved.getProjectId(), "flag.updated", saved.getKey(), updatedBy);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.FLAG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(updatedBy);
        log.setTargetType("flag");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        log.setChanges(changes);
        auditLogService.logAction(log);

        return saved;
    }

    public java.util.List<com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity> getFlagVersions(String projectId, String key) {
        if (versioningService == null) {
            return java.util.Collections.emptyList();
        }
        return versioningService.listVersions(projectId, VersioningService.TYPE_FLAG, key);
    }

    public FeatureFlagEntity rollbackFlag(String projectId, String key, int targetVersion, String actor) {
        if (versioningService == null) {
            throw new IllegalStateException("Versioning service is unavailable");
        }
        FeatureFlagEntity existing = featureFlagRepository.findByKeyAndProjectId(key, projectId);
        if (existing == null) {
            throw new ResourceNotFoundException("Feature flag not found: " + key);
        }
        FeatureFlagEntity snapshot = versioningService.readFlagSnapshot(projectId, key, targetVersion);

        existing.setName(snapshot.getName());
        existing.setDescription(snapshot.getDescription());
        existing.setType(snapshot.getType());
        existing.setTags(snapshot.getTags());
        existing.setEnvironments(snapshot.getEnvironments());
        existing.setStatus(computeStatus(existing.getEnvironments()));
        existing.setUpdatedBy(actor);
        existing.setUpdatedAt(LocalDateTime.now());

        FeatureFlagEntity saved = featureFlagRepository.save(existing);
        evictFlagCache(saved.getProjectId(), saved.getKey());
        versioningService.recordFlagVersion(saved, actor, "Rolled back to v" + targetVersion);
        notifyRealtimeAndWebhooks(saved.getProjectId(), "flag.rolled_back", saved.getKey(), actor);

        AuditLogEntity log = new AuditLogEntity();
        log.setAction(AuditAction.FLAG_UPDATED);
        log.setProjectId(saved.getProjectId());
        log.setActorName(actor);
        log.setTargetType("flag");
        log.setTargetId(saved.getId());
        log.setTargetName(saved.getKey());
        log.setChanges(List.of(new AuditLogEntity.Change("rollback", "current", "v" + targetVersion)));
        auditLogService.logAction(log);

        return saved;
    }

    public boolean deleteFeatureFlag(String key, String projectId) {
        boolean deleted = featureFlagRepository.deleteByKeyAndProjectId(key, projectId) > 0;
        if (deleted) {
            evictFlagCache(projectId, key);
            notifyRealtimeAndWebhooks(projectId, "flag.deleted", key, "system");
        }
        return deleted;
    }

    public FeatureFlagEntity evaluateFeatureFlag(String key, String projectId, String environment) {
        FeatureFlagEntity flag = getFlagByKeyAndProject(key, projectId);
        if (flag != null) {
            flag.setEvaluations(flag.getEvaluations() + 1);

            if (environment != null && flag.getEnvironments() != null) {
                for (EnvironmentConfig env : flag.getEnvironments()) {
                    if (env.getEnvironment() != null && env.getEnvironment().name().equalsIgnoreCase(environment)) {
                        env.setEvaluations(env.getEvaluations() + 1);
                        break;
                    }
                }
            }

            return featureFlagRepository.save(flag);
        }
        return null;
    }

    private FlagStatus computeStatus(List<EnvironmentConfig> environments) {
        if (environments != null) {
            for (EnvironmentConfig env : environments) {
                if (env != null && env.isEnabled()) {
                    return FlagStatus.ENABLED;
                }
            }
        }
        return FlagStatus.DISABLED;
    }

    private void recordEnvironmentChanges(List<EnvironmentConfig> oldEnvs, List<EnvironmentConfig> newEnvs, List<AuditLogEntity.Change> changes) {
        if (oldEnvs == null || newEnvs == null) {
            return;
        }
        for (EnvironmentConfig oldEnv : oldEnvs) {
            if (oldEnv == null || oldEnv.getEnvironment() == null) continue;
            for (EnvironmentConfig newEnv : newEnvs) {
                if (newEnv == null || newEnv.getEnvironment() == null) continue;
                if (oldEnv.getEnvironment().equals(newEnv.getEnvironment())) {
                    if (oldEnv.isEnabled() != newEnv.isEnabled()) {
                        changes.add(new AuditLogEntity.Change(
                                oldEnv.getEnvironment() + " enabled",
                                String.valueOf(oldEnv.isEnabled()),
                                String.valueOf(newEnv.isEnabled())));
                    }
                    if (!Objects.equals(oldEnv.getRolloutPercentage(), newEnv.getRolloutPercentage())) {
                        changes.add(new AuditLogEntity.Change(
                                oldEnv.getEnvironment() + " rollout",
                                String.valueOf(oldEnv.getRolloutPercentage()),
                                String.valueOf(newEnv.getRolloutPercentage())));
                    }
                }
            }
        }
    }

    private void validateEnvironments(List<EnvironmentConfig> environments) {
        if (environments == null) {
            return;
        }
        java.util.Set<Environment> seen = new java.util.HashSet<>();
        for (EnvironmentConfig env : environments) {
            if (env == null) continue;
            if (env.getEnvironment() != null && !seen.add(env.getEnvironment())) {
                throw new IllegalArgumentException("Duplicate environment configuration: " + env.getEnvironment().getValue());
            }
            if (env.getRolloutPercentage() != null && (env.getRolloutPercentage() < 0 || env.getRolloutPercentage() > 100)) {
                throw new IllegalArgumentException("Rollout percentage must be between 0 and 100");
            }
            if (env.getRules() != null) {
                for (TargetingRule rule : env.getRules()) {
                    if (rule != null && rule.getOperator() != null && !rule.getOperator().isBlank()) {
                        TargetingOperator.fromValue(rule.getOperator());
                    }
                }
            }
        }
    }

    private void evictFlagCache(String projectId, String flagKey) {
        if (redisService == null || projectId == null || flagKey == null) {
            return;
        }
        for (Environment env : Environment.values()) {
            redisService.delete(FlagEvaluationService.cacheKey(projectId, env, flagKey));
        }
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
