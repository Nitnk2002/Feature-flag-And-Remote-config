package com.nitnk.FeFlagAndReConfig.services;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;

/**
 * Redis-backed fixed-window rate limiter scoped per (projectId, apiKeyId).
 * Uses an atomic Lua script for INCR + EXPIRE (and TTL self-healing if TTL == -1)
 * so counters can never leak without expiration.
 * Never uses raw API keys or hashes in Redis keys or logs.
 *
 * Fallback policy on Redis failure: FAIL-OPEN (allows the request and logs a warning)
 * so a Redis outage does not block SDK feature flag evaluation in client applications.
 */
@Service
@Slf4j
public class RateLimitService {

    public static final String RATE_LIMIT_PREFIX = "RATE-LIMIT:SDK:";

    public static final DefaultRedisScript<Long> ATOMIC_INCR_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1]) " +
            "if current == 1 or redis.call('TTL', KEYS[1]) == -1 then " +
            "  redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) " +
            "end " +
            "return current",
            Long.class
    );

    public record RateLimitResult(boolean allowed, long limit, long remaining, long resetAtEpochSeconds) {}

    private final RedisTemplate<String, String> redisTemplate;
    private final long maxRequestsPerWindow;
    private final long windowSeconds;

    public RateLimitService(
            RedisTemplate<String, String> redisTemplate,
            @Value("${rate-limit.sdk.requests-per-minute:120}") long maxRequestsPerWindow,
            @Value("${rate-limit.sdk.window-seconds:60}") long windowSeconds) {
        if (maxRequestsPerWindow <= 0) {
            throw new IllegalArgumentException("maxRequestsPerWindow must be greater than zero");
        }
        if (windowSeconds <= 0) {
            throw new IllegalArgumentException("windowSeconds must be greater than zero");
        }
        this.redisTemplate = redisTemplate;
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowSeconds = windowSeconds;
    }

    public RateLimitResult checkSdkRateLimit(String projectId, String apiKeyId) {
        long nowSeconds = Instant.now().getEpochSecond();
        long currentWindow = nowSeconds / windowSeconds;
        long resetAt = (currentWindow + 1) * windowSeconds;

        String redisKey = RATE_LIMIT_PREFIX + projectId + ":" + apiKeyId + ":" + currentWindow;

        try {
            Long count = redisTemplate.execute(
                    ATOMIC_INCR_EXPIRE_SCRIPT,
                    Collections.singletonList(redisKey),
                    String.valueOf(windowSeconds)
            );
            if (count == null) {
                return new RateLimitResult(true, maxRequestsPerWindow, maxRequestsPerWindow, resetAt);
            }
            boolean allowed = count <= maxRequestsPerWindow;
            long remaining = Math.max(0L, maxRequestsPerWindow - count);
            return new RateLimitResult(allowed, maxRequestsPerWindow, remaining, resetAt);
        } catch (Exception e) {
            log.warn("Redis unavailable during SDK rate-limit check for project {}; failing open", projectId, e);
            return new RateLimitResult(true, maxRequestsPerWindow, maxRequestsPerWindow, resetAt);
        }
    }
}
