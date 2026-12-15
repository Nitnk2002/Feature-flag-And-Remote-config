package com.nitnk.FeFlagAndReConfig.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class RedisService {

    private static final String LEGACY_API_KEY_PREFIX = "API-KEY-";
    private static final String API_KEY_HASH_PREFIX = "API-KEY-HASH:";

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisService(RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public <T> T get(String key, Class<T> entityClass) {
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                return null;
            }
            return objectMapper.readValue(value, entityClass);
        } catch (Exception e) {
            log.error("Failed to read key {} from Redis", redactKey(key), e);
            return null;
        }
    }

    public void set(String key, Object o, Long ttl) {
        try {
            String jsonValue = objectMapper.writeValueAsString(o);
            redisTemplate.opsForValue().set(key, jsonValue, ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.error("Failed to write key {} to Redis", redactKey(key), e);
        }
    }

    public void delete(String key) {
        try {
            Boolean isDeleted = redisTemplate.delete(key);
            if (Boolean.TRUE.equals(isDeleted)) {
                log.debug("Cache evicted for key: {}", redactKey(key));
            }
        } catch (Exception e) {
            log.error("Failed to delete cache key: {}", redactKey(key), e);
        }
    }

    public String redactKey(String key) {
        if (key == null) {
            return null;
        }
        if (key.startsWith(API_KEY_HASH_PREFIX)) {
            return API_KEY_HASH_PREFIX + "****";
        }
        if (key.startsWith(LEGACY_API_KEY_PREFIX)) {
            return LEGACY_API_KEY_PREFIX + "****";
        }
        return key;
    }
}
