package com.nitnk.FeFlagAndReConfig.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.RemoteConfigEntity;
import com.nitnk.FeFlagAndReConfig.entity.ResourceVersionEntity;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.ResourceVersionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
public class VersioningService {

    public static final String TYPE_FLAG = "flag";
    public static final String TYPE_CONFIG = "config";

    private final ResourceVersionRepository versionRepository;
    private final ObjectMapper objectMapper;

    public VersioningService(ResourceVersionRepository versionRepository, ObjectMapper objectMapper) {
        this.versionRepository = versionRepository;
        this.objectMapper = objectMapper;
    }

    public ResourceVersionEntity recordFlagVersion(FeatureFlagEntity flag, String changedBy, String summary) {
        return saveVersion(flag.getProjectId(), TYPE_FLAG, flag.getKey(), flag, changedBy, summary);
    }

    public ResourceVersionEntity recordConfigVersion(RemoteConfigEntity config, String changedBy, String summary) {
        return saveVersion(config.getProjectId(), TYPE_CONFIG, config.getKey(), config, changedBy, summary);
    }

    public List<ResourceVersionEntity> listVersions(String projectId, String resourceType, String resourceKey) {
        return versionRepository.findByProjectIdAndResourceTypeAndResourceKeyOrderByVersionDesc(
                projectId, resourceType, resourceKey);
    }

    public FeatureFlagEntity readFlagSnapshot(String projectId, String flagKey, int version) {
        ResourceVersionEntity entry = versionRepository
                .findByProjectIdAndResourceTypeAndResourceKeyAndVersion(projectId, TYPE_FLAG, flagKey, version)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Version " + version + " not found for flag '" + flagKey + "'"));
        try {
            return objectMapper.readValue(entry.getSnapshotJson(), FeatureFlagEntity.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize flag snapshot v" + version, e);
        }
    }

    public RemoteConfigEntity readConfigSnapshot(String projectId, String configKey, int version) {
        ResourceVersionEntity entry = versionRepository
                .findByProjectIdAndResourceTypeAndResourceKeyAndVersion(projectId, TYPE_CONFIG, configKey, version)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Version " + version + " not found for remote config '" + configKey + "'"));
        try {
            return objectMapper.readValue(entry.getSnapshotJson(), RemoteConfigEntity.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize remote config snapshot v" + version, e);
        }
    }

    private ResourceVersionEntity saveVersion(
            String projectId,
            String resourceType,
            String resourceKey,
            Object entity,
            String changedBy,
            String summary) {
        try {
            int nextVersion = versionRepository
                    .findFirstByProjectIdAndResourceTypeAndResourceKeyOrderByVersionDesc(projectId, resourceType, resourceKey)
                    .map(v -> v.getVersion() + 1)
                    .orElse(1);

            ResourceVersionEntity versionEntity = new ResourceVersionEntity();
            versionEntity.setProjectId(projectId);
            versionEntity.setResourceType(resourceType);
            versionEntity.setResourceKey(resourceKey);
            versionEntity.setVersion(nextVersion);
            versionEntity.setSnapshotJson(objectMapper.writeValueAsString(entity));
            versionEntity.setChangedBy(changedBy);
            versionEntity.setChangeSummary(summary);
            versionEntity.setCreatedAt(LocalDateTime.now());
            return versionRepository.save(versionEntity);
        } catch (Exception e) {
            log.warn("Failed to save version snapshot for {}/{} in project {}", resourceType, resourceKey, projectId, e);
            return null;
        }
    }
}
