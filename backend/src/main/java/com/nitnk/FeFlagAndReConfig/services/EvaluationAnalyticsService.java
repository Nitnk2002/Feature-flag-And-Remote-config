package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * Lightweight Redis-counter evaluation analytics service.
 * Uses atomic Lua scripts for INCR+EXPIRE and SADD+EXPIRE to prevent immortal keys,
 * avoids MongoDB writes on the hot SDK evaluation path, never stores user PII/attributes,
 * and isolates failures so analytics errors never affect flag evaluation.
 */
@Service
@Slf4j
public class EvaluationAnalyticsService {

    public static final long DAILY_RETENTION_DAYS = 35L;
    public static final long ACTIVE_SDK_RETENTION_DAYS = 2L;

    public static final DefaultRedisScript<Long> ATOMIC_INCR_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1]) " +
            "if current == 1 or redis.call('TTL', KEYS[1]) == -1 then " +
            "  redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) " +
            "end " +
            "return current",
            Long.class
    );

    public static final DefaultRedisScript<Long> ATOMIC_SADD_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "local added = redis.call('SADD', KEYS[1], ARGV[1]) " +
            "if redis.call('TTL', KEYS[1]) == -1 then " +
            "  redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2])) " +
            "end " +
            "return added",
            Long.class
    );

    public record FlagAnalytics(long total, long enabled, long disabled) {}

    private final RedisTemplate<String, String> redisTemplate;

    public EvaluationAnalyticsService(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void recordEvaluation(String projectId, Environment environment, String flagKey, boolean enabled, String apiKeyId) {
        if (projectId == null || environment == null || flagKey == null) {
            return;
        }
        try {
            String today = LocalDate.now(ZoneOffset.UTC).toString();
            long retentionSeconds = TimeUnit.DAYS.toSeconds(DAILY_RETENTION_DAYS);
            incrementWithTtl(dailyKey(projectId, today), retentionSeconds);
            incrementWithTtl(totalProjectKey(projectId), retentionSeconds);
            incrementWithTtl(flagTotalKey(projectId, environment, flagKey), retentionSeconds);
            if (enabled) {
                incrementWithTtl(flagEnabledKey(projectId, environment, flagKey), retentionSeconds);
            } else {
                incrementWithTtl(flagDisabledKey(projectId, environment, flagKey), retentionSeconds);
            }
            if (apiKeyId != null && !apiKeyId.isBlank()) {
                recordSdkActivity(projectId, apiKeyId);
            }
        } catch (Exception e) {
            log.warn("Analytics recording failed for project {} flag {}; continuing without impacting evaluation", projectId, flagKey, e);
        }
    }

    public void recordSdkActivity(String projectId, String apiKeyId) {
        if (projectId == null || apiKeyId == null || apiKeyId.isBlank()) {
            return;
        }
        try {
            String today = LocalDate.now(ZoneOffset.UTC).toString();
            String key = activeSdksKey(projectId, today);
            long ttlSeconds = TimeUnit.DAYS.toSeconds(ACTIVE_SDK_RETENTION_DAYS);
            redisTemplate.execute(
                    ATOMIC_SADD_EXPIRE_SCRIPT,
                    Collections.singletonList(key),
                    apiKeyId,
                    String.valueOf(ttlSeconds)
            );
        } catch (Exception e) {
            log.warn("Failed to record SDK activity for project {}", projectId, e);
        }
    }

    public long getEvaluationsToday(String projectId) {
        if (projectId == null) return 0L;
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        return getLongCounter(dailyKey(projectId, today));
    }

    public long getTotalEvaluations(String projectId) {
        if (projectId == null) return 0L;
        return getLongCounter(totalProjectKey(projectId));
    }

    public long getConnectedSdksToday(String projectId) {
        if (projectId == null) return 0L;
        try {
            String today = LocalDate.now(ZoneOffset.UTC).toString();
            Long count = redisTemplate.opsForSet().size(activeSdksKey(projectId, today));
            return count != null ? count : 0L;
        } catch (Exception e) {
            log.warn("Failed to read connected SDK count for project {}", projectId, e);
            return 0L;
        }
    }

    public FlagAnalytics getFlagAnalytics(String projectId, Environment environment, String flagKey) {
        long total = getLongCounter(flagTotalKey(projectId, environment, flagKey));
        long enabled = getLongCounter(flagEnabledKey(projectId, environment, flagKey));
        long disabled = getLongCounter(flagDisabledKey(projectId, environment, flagKey));
        return new FlagAnalytics(total, enabled, disabled);
    }

    private void incrementWithTtl(String key, long ttlSeconds) {
        redisTemplate.execute(
                ATOMIC_INCR_EXPIRE_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(ttlSeconds)
        );
    }

    private long getLongCounter(String key) {
        try {
            String raw = redisTemplate.opsForValue().get(key);
            return raw != null ? Long.parseLong(raw) : 0L;
        } catch (Exception e) {
            log.warn("Failed to read analytics counter {}", key, e);
            return 0L;
        }
    }

    public static String totalProjectKey(String projectId) {
        return "ANALYTICS:TOTAL:" + projectId;
    }

    public static String dailyKey(String projectId, String isoDate) {
        return "ANALYTICS:DAILY:" + projectId + ":" + isoDate;
    }

    public static String flagTotalKey(String projectId, Environment env, String flagKey) {
        return "ANALYTICS:FLAG:" + projectId + ":" + env.name() + ":" + flagKey + ":TOTAL";
    }

    public static String flagEnabledKey(String projectId, Environment env, String flagKey) {
        return "ANALYTICS:FLAG:" + projectId + ":" + env.name() + ":" + flagKey + ":ENABLED";
    }

    public static String flagDisabledKey(String projectId, Environment env, String flagKey) {
        return "ANALYTICS:FLAG:" + projectId + ":" + env.name() + ":" + flagKey + ":DISABLED";
    }

    public static String activeSdksKey(String projectId, String isoDate) {
        return "ANALYTICS:ACTIVE_SDKS:" + projectId + ":" + isoDate;
    }
}
