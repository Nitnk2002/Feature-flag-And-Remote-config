package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.ApiKeyRepository;
import com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ApiKeyService {

    public static final String CACHE_KEY_PREFIX = "API-KEY-HASH:";
    public static final long CACHE_TTL_SECONDS = 3600L;

    public record CreatedApiKey(ApiKeyEntity entity, String rawKey) {}

    private final ApiKeyRepository apiKeyRepository;
    private final RedisService redisService;

    public ApiKeyService(ApiKeyRepository apiKeyRepository, RedisService redisService) {
        this.apiKeyRepository = apiKeyRepository;
        this.redisService = redisService;
    }

    public static String cacheKey(String keyHash) {
        return CACHE_KEY_PREFIX + keyHash;
    }

    public List<ApiKeyEntity> getApiKeysByProjectId(String projectId) {
        return apiKeyRepository.findByProjectId(projectId);
    }

    public Page<ApiKeyEntity> getApiKeysByProjectId(String projectId, Pageable pageable) {
        return apiKeyRepository.findByProjectId(projectId, pageable);
    }

    public CreatedApiKey createApiKey(String name, String projectId, Environment env, String type, String createdBy) {
        String rawKey = ApiKeyGenerator.generateApiKey(env);
        String keyHash = ApiKeyGenerator.hashApiKey(rawKey);
        String keyPrefix = ApiKeyGenerator.extractPrefix(rawKey);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setName(name);
        entity.setProjectId(projectId);
        entity.setEnvironment(env);
        entity.setType(type);
        entity.setKeyHash(keyHash);
        entity.setKeyPrefix(keyPrefix);
        entity.setKey(null); // Never persist raw API keys
        entity.setRevoked(false);
        entity.setCreatedBy(createdBy);
        entity.setCreatedAt(LocalDateTime.now());

        ApiKeyEntity saved = apiKeyRepository.save(entity);
        return new CreatedApiKey(saved, rawKey);
    }

    public CreatedApiKey rotateApiKey(String id, String projectId, String rotatedBy) {
        if (id == null || id.isBlank() || projectId == null || projectId.isBlank()) {
            throw new IllegalArgumentException("API key ID and project ID must not be blank");
        }
        ApiKeyEntity existing = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found: " + id));
        if (existing.getProjectId() == null || !existing.getProjectId().equals(projectId)) {
            throw new AccessDeniedException("API key does not belong to this project");
        }
        if (existing.isRevoked()) {
            throw new IllegalArgumentException("Cannot rotate a revoked API key");
        }

        evictCache(existing);

        String newRawKey = ApiKeyGenerator.generateApiKey(existing.getEnvironment());
        existing.setKeyHash(ApiKeyGenerator.hashApiKey(newRawKey));
        existing.setKeyPrefix(ApiKeyGenerator.extractPrefix(newRawKey));
        existing.setKey(null);
        existing.setCreatedBy(rotatedBy);

        ApiKeyEntity saved = apiKeyRepository.save(existing);
        return new CreatedApiKey(saved, newRawKey);
    }

    public void revokeApiKey(String id, String projectId) {
        if (id == null || id.isBlank() || projectId == null || projectId.isBlank()) {
            throw new IllegalArgumentException("API key ID and project ID must not be blank");
        }
        ApiKeyEntity existing = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found: " + id));
        if (existing.getProjectId() == null || !existing.getProjectId().equals(projectId)) {
            throw new AccessDeniedException("API key does not belong to this project");
        }
        evictCache(existing);
        apiKeyRepository.deleteById(id);
    }

    private void evictCache(ApiKeyEntity existing) {
        if (existing.getKeyHash() != null && !existing.getKeyHash().isBlank()) {
            redisService.delete(cacheKey(existing.getKeyHash()));
        }
        if (existing.getKey() != null && !existing.getKey().isBlank()) {
            redisService.delete(cacheKey(ApiKeyGenerator.hashApiKey(existing.getKey())));
        }
    }
}
