package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.FlagType;
import com.nitnk.FeFlagAndReConfig.services.EvaluationAnalyticsService;
import com.nitnk.FeFlagAndReConfig.services.RateLimitService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Real end-to-end live infrastructure integration test requiring running MongoDB (localhost:27017)
 * and Redis (localhost:6379). Never uses mocks for MongoDB or Redis.
 *
 * Run with:
 *   docker compose up -d
 *   $env:RUN_LIVE_INTEGRATION_TESTS="true"
 *   $env:JWT_SECRET="Your32ByteOrLongerSecretKeyForTesting!"
 *   .\mvnw.cmd test -Dtest=LiveMongoRedisIntegrationTests
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "rate-limit.sdk.requests-per-minute=3",
        "rate-limit.sdk.window-seconds=60"
})
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_INTEGRATION_TESTS", matches = "true")
class LiveMongoRedisIntegrationTests {

    @Autowired private MongoTemplate mongoTemplate;
    @Autowired private RedisTemplate<String, String> redisTemplate;
    @Autowired private EvaluationAnalyticsService analyticsService;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void verifyMongoDbIndexesAndUniqueConstraints() {
        List<IndexInfo> userIndexes = mongoTemplate.indexOps(UserEntity.class).getIndexInfo();
        assertTrue(userIndexes.stream().anyMatch(i -> i.isUnique()
                && i.getIndexFields().stream().anyMatch(f -> f.getKey().equals("username"))));

        List<IndexInfo> projectIndexes = mongoTemplate.indexOps(ProjectEntity.class).getIndexInfo();
        assertTrue(projectIndexes.stream().anyMatch(i -> i.isUnique() && "org_slug_unique_idx".equals(i.getName())));
        assertTrue(projectIndexes.stream().anyMatch(i -> "project_org_created_idx".equals(i.getName())));

        List<IndexInfo> flagIndexes = mongoTemplate.indexOps(FeatureFlagEntity.class).getIndexInfo();
        assertTrue(flagIndexes.stream().anyMatch(i -> i.isUnique() && "project_flag_key_unique_idx".equals(i.getName())));
        assertTrue(flagIndexes.stream().anyMatch(i -> "project_flag_status_idx".equals(i.getName())));
        assertTrue(flagIndexes.stream().anyMatch(i -> "project_flag_created_idx".equals(i.getName())));

        List<IndexInfo> configIndexes = mongoTemplate.indexOps(RemoteConfigEntity.class).getIndexInfo();
        assertTrue(configIndexes.stream().anyMatch(i -> i.isUnique() && "project_config_key_unique_idx".equals(i.getName())));

        List<IndexInfo> auditIndexes = mongoTemplate.indexOps(AuditLogEntity.class).getIndexInfo();
        Optional<IndexInfo> tsIdx = auditIndexes.stream()
                .filter(i -> "project_timestamp_idx".equals(i.getName()))
                .findFirst();
        assertTrue(tsIdx.isPresent());
        assertTrue(tsIdx.get().getIndexFields().stream().anyMatch(f -> f.getKey().equals("_id")));

        // Verify live E11000 duplicate key enforcement on (projectId, key)
        String testProj = "live-idx-proj-" + UUID.randomUUID();
        try {
            FeatureFlagEntity f1 = new FeatureFlagEntity();
            f1.setProjectId(testProj);
            f1.setKey("dup_live_key");
            f1.setType(FlagType.BOOLEAN);
            mongoTemplate.insert(f1);

            FeatureFlagEntity f2 = new FeatureFlagEntity();
            f2.setProjectId(testProj);
            f2.setKey("dup_live_key");
            f2.setType(FlagType.BOOLEAN);
            assertThrows(DuplicateKeyException.class, () -> mongoTemplate.insert(f2));
        } finally {
            mongoTemplate.remove(
                    org.springframework.data.mongodb.core.query.Query.query(
                            org.springframework.data.mongodb.core.query.Criteria.where("projectId").is(testProj)),
                    FeatureFlagEntity.class);
        }
    }

    @Test
    void verifyRedisLuaScripts_finiteTtls_andConcurrentIncrements() throws Exception {
        String counterKey = "live:test:incr:" + UUID.randomUUID();
        String setKey = "live:test:sadd:" + UUID.randomUUID();
        try {
            // Concurrent increments via atomic Lua script -> zero lost updates
            int threads = 20;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return redisTemplate.execute(
                            RateLimitService.ATOMIC_INCR_EXPIRE_SCRIPT,
                            Collections.singletonList(counterKey),
                            "60");
                }));
            }
            start.countDown();
            for (Future<Long> f : futures) {
                assertNotNull(f.get(5, TimeUnit.SECONDS));
            }
            pool.shutdown();

            assertEquals("20", redisTemplate.opsForValue().get(counterKey));
            Long counterTtl = redisTemplate.getExpire(counterKey, TimeUnit.SECONDS);
            assertNotNull(counterTtl);
            assertTrue(counterTtl > 0 && counterTtl <= 60, "Rate-limit counter must have finite TTL");

            // Atomic SADD + EXPIRE script
            redisTemplate.execute(
                    EvaluationAnalyticsService.ATOMIC_SADD_EXPIRE_SCRIPT,
                    Collections.singletonList(setKey),
                    "sdk-1", "120");
            redisTemplate.execute(
                    EvaluationAnalyticsService.ATOMIC_SADD_EXPIRE_SCRIPT,
                    Collections.singletonList(setKey),
                    "sdk-2", "120");
            assertEquals(2L, redisTemplate.opsForSet().size(setKey));
            Long setTtl = redisTemplate.getExpire(setKey, TimeUnit.SECONDS);
            assertNotNull(setTtl);
            assertTrue(setTtl > 0 && setTtl <= 120, "Active SDK set must have finite TTL");
        } finally {
            redisTemplate.delete(counterKey);
            redisTemplate.delete(setKey);
        }
    }

    @Test
    void verifyLiveSdkRateLimiting_analytics_andPaginatedTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String userAEmail = "live-a-" + suffix + "@example.com";
        String userBEmail = "live-b-" + suffix + "@example.com";

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Live A", "username", userAEmail, "email", userAEmail, "password", "StrongPass123!"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Live B", "username", userBEmail, "email", userBEmail, "password", "StrongPass123!"))))
                .andExpect(status().isCreated());

        JsonNode authA = objectMapper.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", userAEmail, "password", "StrongPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode authB = objectMapper.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", userBEmail, "password", "StrongPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        String jwtA = authA.get("token").asText();
        String projA = authA.get("projectId").asText();
        String jwtB = authB.get("token").asText();

        // Create 3 flags in Project A -> verify pagination (size=2) + User B 403 isolation
        for (int i = 1; i <= 3; i++) {
            mockMvc.perform(post("/api/projects/" + projA + "/flags")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"key\":\"live_flag_" + i + "\",\"name\":\"Flag " + i + "\",\"type\":\"boolean\"," +
                                    "\"environments\":[{\"environment\":\"development\",\"enabled\":true}]}"))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/projects/" + projA + "/flags?page=0&size=2")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/projects/" + projA + "/flags?page=0&size=2")
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());

        // Create SDK API key -> 3 requests succeed (limit=3), 4th returns HTTP 429 + Retry-After
        JsonNode keyNode = objectMapper.readTree(mockMvc.perform(post("/api/projects/" + projA + "/api-keys")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Live Dev Key\",\"environment\":\"development\",\"type\":\"client\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String rawKey = keyNode.get("key").asText();

        for (int i = 1; i <= 3; i++) {
            mockMvc.perform(post("/api/client/flags/live_flag_1/evaluate")
                            .header("X-API-KEY", rawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"u-" + i + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-RateLimit-Limit", "3"))
                    .andExpect(header().string("X-RateLimit-Remaining", String.valueOf(3 - i)));
        }

        mockMvc.perform(post("/api/client/flags/live_flag_1/evaluate")
                        .header("X-API-KEY", rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"u-4\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        // Verify live Redis analytics + dashboard stats
        assertEquals(3L, analyticsService.getEvaluationsToday(projA));
        assertEquals(1L, analyticsService.getConnectedSdksToday(projA));
        mockMvc.perform(get("/api/projects/" + projA + "/dashboard/stats")
                        .header("Authorization", "Bearer " + jwtA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalFlags").value(3))
                .andExpect(jsonPath("$.activeFlags").value(3))
                .andExpect(jsonPath("$.evaluationsToday").value(3))
                .andExpect(jsonPath("$.connectedSdks").value(1));
    }
}
