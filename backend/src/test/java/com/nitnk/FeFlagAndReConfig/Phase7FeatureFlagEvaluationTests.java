package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.config.CorsConfig;
import com.nitnk.FeFlagAndReConfig.config.SpringSecurity;
import com.nitnk.FeFlagAndReConfig.controller.*;
import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.entity.*;
import com.nitnk.FeFlagAndReConfig.enums.*;
import com.nitnk.FeFlagAndReConfig.exception.GlobalExceptionHandler;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.filter.JwtFilter;
import com.nitnk.FeFlagAndReConfig.repository.*;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Phase7FeatureFlagEvaluationTests {

    // ==================== UNIT TESTS ====================

    @Nested
    @ExtendWith(MockitoExtension.class)
    class EvaluationEngineUnitTests {

        @Mock private FeatureFlagRepository featureFlagRepository;
        @Mock private RedisService redisService;

        private FlagEvaluationService evaluationService;

        @BeforeEach
        void setUp() {
            evaluationService = new FlagEvaluationService(featureFlagRepository, redisService);
        }

        private FeatureFlagEntity flagWithEnv(String projectId, String key, EnvironmentConfig... envs) {
            FeatureFlagEntity flag = new FeatureFlagEntity();
            flag.setId("id-" + key);
            flag.setProjectId(projectId);
            flag.setKey(key);
            flag.setType(FlagType.BOOLEAN);
            flag.setEnvironments(Arrays.asList(envs));
            return flag;
        }

        @Test
        void flagNotFound_returnsSafeFallback() {
            when(featureFlagRepository.findByKeyAndProjectId("missing_flag", "proj-1")).thenReturn(null);

            FlagEvaluationResponse res = evaluationService.evaluate(
                    "proj-1", Environment.DEVELOPMENT, "missing_flag", new FlagEvaluationRequest("user-1", null));

            assertEquals("missing_flag", res.getFlagKey());
            assertFalse(res.isEnabled());
            assertEquals(false, res.getValue());
            assertEquals(EvaluationReason.FLAG_NOT_FOUND, res.getReason());
            assertEquals(Environment.DEVELOPMENT, res.getEnvironment());
        }

        @Test
        void flagDisabled_overridesTargetingAnd100PercentRollout() {
            TargetingRule rule = new TargetingRule();
            rule.setConditions(List.of(new TargetingCondition("country", TargetingOperator.EQUALS, "IN")));
            rule.setMatchType(MatchType.ALL);
            EnvironmentConfig env = new EnvironmentConfig(Environment.PRODUCTION, false, 100, List.of(rule), List.of("user-1"), 0, true);
            when(featureFlagRepository.findByKeyAndProjectId("beta", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "beta", env));

            FlagEvaluationResponse res = evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "beta", new FlagEvaluationRequest("user-1", Map.of("country", "IN")));

            assertFalse(res.isEnabled());
            assertEquals(false, res.getValue());
            assertEquals(EvaluationReason.FLAG_DISABLED, res.getReason());
        }

        @Test
        void defaultEvaluation_whenEnabledAndNoRolloutOrRulesMatch() {
            EnvironmentConfig env = new EnvironmentConfig(Environment.DEVELOPMENT, true, null, null, null, 0, true);
            when(featureFlagRepository.findByKeyAndProjectId("simple", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "simple", env));

            FlagEvaluationResponse res = evaluationService.evaluate(
                    "proj-1", Environment.DEVELOPMENT, "simple", new FlagEvaluationRequest("user-1", null));

            assertTrue(res.isEnabled());
            assertEquals(true, res.getValue());
            assertEquals(EvaluationReason.DEFAULT, res.getReason());
        }

        @Test
        void targetingOperators_equals_notEquals_in_notIn_exists_notExists() {
            TargetingRule eqRule = new TargetingRule();
            eqRule.setConditions(List.of(new TargetingCondition("country", TargetingOperator.EQUALS, "IN")));
            assertTrue(evaluationService.matchesRule(eqRule, Map.of("country", "IN")));
            assertFalse(evaluationService.matchesRule(eqRule, Map.of("country", "US")));

            TargetingRule neqRule = new TargetingRule();
            neqRule.setConditions(List.of(new TargetingCondition("country", TargetingOperator.NOT_EQUALS, "US")));
            assertTrue(evaluationService.matchesRule(neqRule, Map.of("country", "IN")));
            assertFalse(evaluationService.matchesRule(neqRule, Map.of("country", "US")));
            assertFalse(evaluationService.matchesRule(neqRule, Collections.emptyMap())); // missing attribute safe

            TargetingRule inRule = new TargetingRule();
            inRule.setConditions(List.of(new TargetingCondition("plan", TargetingOperator.IN, List.of("pro", "premium"))));
            assertTrue(evaluationService.matchesRule(inRule, Map.of("plan", "premium")));
            assertFalse(evaluationService.matchesRule(inRule, Map.of("plan", "free")));

            TargetingRule notInRule = new TargetingRule();
            notInRule.setConditions(List.of(new TargetingCondition("plan", TargetingOperator.NOT_IN, List.of("free", "trial"))));
            assertTrue(evaluationService.matchesRule(notInRule, Map.of("plan", "premium")));
            assertFalse(evaluationService.matchesRule(notInRule, Map.of("plan", "free")));
            assertFalse(evaluationService.matchesRule(notInRule, Collections.emptyMap()));

            TargetingRule existsRule = new TargetingRule();
            existsRule.setConditions(List.of(new TargetingCondition("role", TargetingOperator.EXISTS, null)));
            assertTrue(evaluationService.matchesRule(existsRule, Map.of("role", "admin")));
            assertFalse(evaluationService.matchesRule(existsRule, Map.of("role", "  ")));
            assertFalse(evaluationService.matchesRule(existsRule, Collections.emptyMap()));

            TargetingRule notExistsRule = new TargetingRule();
            notExistsRule.setConditions(List.of(new TargetingCondition("betaOptOut", TargetingOperator.NOT_EXISTS, null)));
            assertTrue(evaluationService.matchesRule(notExistsRule, Collections.emptyMap()));
            assertFalse(evaluationService.matchesRule(notExistsRule, Map.of("betaOptOut", "true")));
        }

        @Test
        void targetingMatchTypes_ALL_and_ANY_withMissingAttributes() {
            List<TargetingCondition> conditions = List.of(
                    new TargetingCondition("country", TargetingOperator.EQUALS, "IN"),
                    new TargetingCondition("plan", TargetingOperator.EQUALS, "premium")
            );

            TargetingRule allRule = new TargetingRule();
            allRule.setConditions(conditions);
            allRule.setMatchType(MatchType.ALL);

            assertTrue(evaluationService.matchesRule(allRule, Map.of("country", "IN", "plan", "premium")));
            assertFalse(evaluationService.matchesRule(allRule, Map.of("country", "IN")));
            assertFalse(evaluationService.matchesRule(allRule, null));

            TargetingRule anyRule = new TargetingRule();
            anyRule.setConditions(conditions);
            anyRule.setMatchType(MatchType.ANY);

            assertTrue(evaluationService.matchesRule(anyRule, Map.of("country", "IN")));
            assertTrue(evaluationService.matchesRule(anyRule, Map.of("plan", "premium")));
            assertFalse(evaluationService.matchesRule(anyRule, Map.of("country", "US", "plan", "free")));
        }

        @Test
        void percentageRollout_0PercentNeverEnables_100PercentAlwaysEnables_andDeterministicStability() {
            EnvironmentConfig zeroEnv = new EnvironmentConfig(Environment.PRODUCTION, true, 0, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("zero_flag", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "zero_flag", zeroEnv));
            for (int i = 0; i < 100; i++) {
                FlagEvaluationResponse r = evaluationService.evaluate(
                        "proj-1", Environment.PRODUCTION, "zero_flag", new FlagEvaluationRequest("user-" + i, null));
                assertFalse(r.isEnabled());
                assertEquals(EvaluationReason.PERCENTAGE_ROLLOUT, r.getReason());
            }

            EnvironmentConfig fullEnv = new EnvironmentConfig(Environment.PRODUCTION, true, 100, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("full_flag", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "full_flag", fullEnv));
            for (int i = 0; i < 100; i++) {
                FlagEvaluationResponse r = evaluationService.evaluate(
                        "proj-1", Environment.PRODUCTION, "full_flag", new FlagEvaluationRequest("user-" + i, null));
                assertTrue(r.isEnabled());
                assertEquals(EvaluationReason.PERCENTAGE_ROLLOUT, r.getReason());
            }

            // Repeated evaluation for same user+flag+env is strictly identical
            EnvironmentConfig fiftyEnv = new EnvironmentConfig(Environment.PRODUCTION, true, 50, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("rollout_50", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "rollout_50", fiftyEnv));
            boolean firstResult = evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "rollout_50", new FlagEvaluationRequest("stable-user-42", null)).isEnabled();
            for (int i = 0; i < 50; i++) {
                assertEquals(firstResult, evaluationService.evaluate(
                        "proj-1", Environment.PRODUCTION, "rollout_50", new FlagEvaluationRequest("stable-user-42", null)).isEnabled());
            }
        }

        @Test
        void percentageRollout_independentAcrossFlagsAndEnvironments() {
            int differentAcrossFlags = 0;
            int differentAcrossEnvs = 0;
            for (int i = 0; i < 100; i++) {
                String uid = "user-" + i;
                int b1 = evaluationService.computeDeterministicBucket("proj-1", Environment.PRODUCTION, "flag_a", uid);
                int b2 = evaluationService.computeDeterministicBucket("proj-1", Environment.PRODUCTION, "flag_b", uid);
                int b3 = evaluationService.computeDeterministicBucket("proj-1", Environment.DEVELOPMENT, "flag_a", uid);
                assertTrue(b1 >= 0 && b1 < 100);
                if (b1 != b2) differentAcrossFlags++;
                if (b1 != b3) differentAcrossEnvs++;
            }
            assertTrue(differentAcrossFlags > 80, "Different flags must produce independent rollout buckets");
            assertTrue(differentAcrossEnvs > 80, "Different environments must produce independent rollout buckets");
        }

        @Test
        void invalidPercentageAndInvalidOperator_rejected() {
            EnvironmentConfig invalidPct = new EnvironmentConfig(Environment.PRODUCTION, true, 150, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("bad_pct", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "bad_pct", invalidPct));
            assertThrows(IllegalArgumentException.class, () -> evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "bad_pct", new FlagEvaluationRequest("user-1", null)));

            assertThrows(IllegalArgumentException.class, () -> TargetingOperator.fromValue("SCRIPT_EXEC"));
        }

        @Test
        void environmentAndProjectIsolation_verified() {
            EnvironmentConfig devOn = new EnvironmentConfig(Environment.DEVELOPMENT, true, 100, null, null, 0);
            EnvironmentConfig prodOff = new EnvironmentConfig(Environment.PRODUCTION, false, 0, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("env_flag", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "env_flag", devOn, prodOff));
            when(featureFlagRepository.findByKeyAndProjectId("env_flag", "proj-2"))
                    .thenReturn(null);

            FlagEvaluationResponse devRes = evaluationService.evaluate(
                    "proj-1", Environment.DEVELOPMENT, "env_flag", new FlagEvaluationRequest("u1", null));
            FlagEvaluationResponse prodRes = evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "env_flag", new FlagEvaluationRequest("u1", null));
            FlagEvaluationResponse otherProjRes = evaluationService.evaluate(
                    "proj-2", Environment.DEVELOPMENT, "env_flag", new FlagEvaluationRequest("u1", null));

            assertTrue(devRes.isEnabled());
            assertFalse(prodRes.isEnabled());
            assertEquals(EvaluationReason.FLAG_DISABLED, prodRes.getReason());
            assertFalse(otherProjRes.isEnabled());
            assertEquals(EvaluationReason.FLAG_NOT_FOUND, otherProjRes.getReason());
        }

        @Test
        void numericBooleanComparisons_emptyConditions_andCsvInNotIn() {
            // Numeric equality across Integer/Double and safe Double.NaN handling
            TargetingRule numRule = new TargetingRule();
            numRule.setConditions(List.of(new TargetingCondition("tier", TargetingOperator.EQUALS, 10.0)));
            assertTrue(evaluationService.matchesRule(numRule, Map.of("tier", 10)));
            assertFalse(evaluationService.matchesRule(numRule, Map.of("tier", Double.NaN)));

            // Boolean equality
            TargetingRule boolRule = new TargetingRule();
            boolRule.setConditions(List.of(new TargetingCondition("isBeta", TargetingOperator.EQUALS, true)));
            assertTrue(evaluationService.matchesRule(boolRule, Map.of("isBeta", true)));
            assertFalse(evaluationService.matchesRule(boolRule, Map.of("isBeta", false)));

            // CSV IN / NOT_IN and null expected value
            TargetingRule csvIn = new TargetingRule();
            csvIn.setConditions(List.of(new TargetingCondition("region", TargetingOperator.IN, "IN, SG, US")));
            assertTrue(evaluationService.matchesRule(csvIn, Map.of("region", "SG")));
            assertFalse(evaluationService.matchesRule(csvIn, Map.of("region", "EU")));

            TargetingRule nullExpected = new TargetingRule();
            nullExpected.setConditions(List.of(new TargetingCondition("region", TargetingOperator.IN, null)));
            assertFalse(evaluationService.matchesRule(nullExpected, Map.of("region", "IN")));

            // Empty condition list explicitly returns false
            TargetingRule emptyRule = new TargetingRule();
            emptyRule.setConditions(Collections.emptyList());
            assertFalse(evaluationService.matchesRule(emptyRule, Map.of("country", "IN")));
        }

        @Test
        void redisCacheHit_skipsDb_andRedisFailureFallsBackToMongo() {
            EnvironmentConfig cachedEnv = new EnvironmentConfig(Environment.PRODUCTION, true, null, null, null, 0, true);
            String cacheKey = FlagEvaluationService.cacheKey("proj-1", Environment.PRODUCTION, "cached_flag");
            when(redisService.get(cacheKey, EnvironmentConfig.class)).thenReturn(cachedEnv);

            FlagEvaluationResponse hit = evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "cached_flag", new FlagEvaluationRequest("u1", null));
            assertTrue(hit.isEnabled());
            assertEquals(EvaluationReason.DEFAULT, hit.getReason());
            verify(featureFlagRepository, never()).findByKeyAndProjectId("cached_flag", "proj-1");

            // Simulate Redis outage (RedisService returns null on connection failure -> falls back to MongoDB)
            String fallbackKey = FlagEvaluationService.cacheKey("proj-1", Environment.PRODUCTION, "fallback_flag");
            when(redisService.get(fallbackKey, EnvironmentConfig.class)).thenReturn(null);
            EnvironmentConfig dbEnv = new EnvironmentConfig(Environment.PRODUCTION, true, 100, null, null, 0);
            when(featureFlagRepository.findByKeyAndProjectId("fallback_flag", "proj-1"))
                    .thenReturn(flagWithEnv("proj-1", "fallback_flag", dbEnv));

            FlagEvaluationResponse fallback = evaluationService.evaluate(
                    "proj-1", Environment.PRODUCTION, "fallback_flag", new FlagEvaluationRequest("u1", null));
            assertTrue(fallback.isEnabled());
            assertEquals(EvaluationReason.PERCENTAGE_ROLLOUT, fallback.getReason());
        }
    }

    // ==================== API & SECURITY INTEGRATION TESTS ====================

    @Nested
    @WebMvcTest(controllers = {
            UserController.class,
            FeatureFlagController.class,
            ApiKeyController.class,
            SdkController.class
    })
    @Import({
            SpringSecurity.class,
            CorsConfig.class,
            JwtFilter.class,
            ApiKeyFilter.class,
            JwtUtil.class,
            GlobalExceptionHandler.class,
            UserDetailsServiceImpl.class,
            AuthorizationService.class,
            UserService.class,
            OrganizationService.class,
            ProjectService.class,
            FeatureFlagService.class,
            FlagEvaluationService.class,
            RemoteConfigService.class,
            ApiKeyService.class,
            AuditLogService.class,
            RedisService.class,
            RateLimitService.class,
            EvaluationAnalyticsService.class
    })
    class EvaluationSecurityAndApiTests {

        @Autowired private MockMvc mockMvc;
        @Autowired private ObjectMapper objectMapper;

        @MockitoBean private UserRepository userRepository;
        @MockitoBean private OrganizationRepository organizationRepository;
        @MockitoBean private ProjectRepository projectRepository;
        @MockitoBean private FeatureFlagRepository featureFlagRepository;
        @MockitoBean private RemoteConfigRepository remoteConfigRepository;
        @MockitoBean private ApiKeyRepository apiKeyRepository;
        @MockitoBean private AuditLogRepository auditLogRepository;
        @MockitoBean private RedisTemplate<String, String> redisTemplate;

        private final Map<String, UserEntity> users = new ConcurrentHashMap<>();
        private final Map<String, OrganizationEntity> orgs = new ConcurrentHashMap<>();
        private final Map<String, ProjectEntity> projects = new ConcurrentHashMap<>();
        private final Map<String, FeatureFlagEntity> flags = new ConcurrentHashMap<>();
        private final Map<String, ApiKeyEntity> apiKeys = new ConcurrentHashMap<>();
        private final Map<String, String> redisStore = new ConcurrentHashMap<>();

        @SuppressWarnings("unchecked")
        @BeforeEach
        void setupStubs() {
            users.clear(); orgs.clear(); projects.clear(); flags.clear(); apiKeys.clear(); redisStore.clear();

            when(userRepository.save(any())).thenAnswer(i -> { UserEntity u = i.getArgument(0); if (u.getId() == null) u.setId(UUID.randomUUID().toString()); users.put(u.getId(), u); return u; });
            when(userRepository.findByUsername(anyString())).thenAnswer(i -> users.values().stream().filter(u -> i.getArgument(0).equals(u.getUsername())).findFirst().orElse(null));
            when(userRepository.existsByUsername(anyString())).thenAnswer(i -> users.values().stream().anyMatch(u -> i.getArgument(0).equals(u.getUsername())));
            when(userRepository.existsByEmail(anyString())).thenAnswer(i -> users.values().stream().anyMatch(u -> i.getArgument(0).equals(u.getEmail())));

            when(organizationRepository.save(any())).thenAnswer(i -> { OrganizationEntity o = i.getArgument(0); if (o.getId() == null) o.setId(UUID.randomUUID().toString()); orgs.put(o.getId(), o); return o; });
            when(organizationRepository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(orgs.get(i.getArgument(0))));
            when(organizationRepository.findBySlug(anyString())).thenAnswer(i -> orgs.values().stream().filter(o -> i.getArgument(0).equals(o.getSlug())).findFirst().orElse(null));

            when(projectRepository.save(any())).thenAnswer(i -> { ProjectEntity p = i.getArgument(0); if (p.getId() == null) p.setId(UUID.randomUUID().toString()); projects.put(p.getId(), p); return p; });
            when(projectRepository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(projects.get(i.getArgument(0))));
            when(projectRepository.findByOrgId(anyString())).thenAnswer(i -> projects.values().stream().filter(p -> i.getArgument(0).equals(p.getOrgId())).toList());
            when(projectRepository.existsByOrgIdAndSlug(anyString(), anyString())).thenReturn(false);

            when(featureFlagRepository.save(any())).thenAnswer(i -> { FeatureFlagEntity f = i.getArgument(0); if (f.getId() == null) f.setId(UUID.randomUUID().toString()); flags.put(f.getId(), f); return f; });
            when(featureFlagRepository.findByKeyAndProjectId(anyString(), anyString())).thenAnswer(i -> flags.values().stream().filter(f -> i.getArgument(0).equals(f.getKey()) && i.getArgument(1).equals(f.getProjectId())).findFirst().orElse(null));
            when(featureFlagRepository.existsByKeyAndProjectId(anyString(), anyString())).thenAnswer(i -> flags.values().stream().anyMatch(f -> i.getArgument(0).equals(f.getKey()) && i.getArgument(1).equals(f.getProjectId())));

            when(apiKeyRepository.save(any())).thenAnswer(i -> { ApiKeyEntity k = i.getArgument(0); if (k.getId() == null) k.setId(UUID.randomUUID().toString()); apiKeys.put(k.getId(), k); return k; });
            when(apiKeyRepository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(apiKeys.get(i.getArgument(0))));
            when(apiKeyRepository.findByKeyHash(anyString())).thenAnswer(i -> apiKeys.values().stream().filter(k -> i.getArgument(0).equals(k.getKeyHash())).findFirst().orElse(null));
            doAnswer(i -> { apiKeys.remove((String) i.getArgument(0)); return null; }).when(apiKeyRepository).deleteById(anyString());

            when(auditLogRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            ValueOperations<String, String> valueOps = mock(ValueOperations.class);
            when(redisTemplate.opsForValue()).thenReturn(valueOps);
            when(valueOps.get(anyString())).thenAnswer(i -> redisStore.get((String) i.getArgument(0)));
            doAnswer(i -> { redisStore.put((String) i.getArgument(0), (String) i.getArgument(1)); return null; })
                    .when(valueOps).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
            when(redisTemplate.delete(anyString())).thenAnswer(i -> redisStore.remove((String) i.getArgument(0)) != null);
        }

        private JsonNode signupAndLogin(String name, String username, String email) throws Exception {
            mockMvc.perform(post("/api/auth/signup")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", name, "username", username, "email", email, "password", "StrongPass123!"))))
                    .andExpect(status().isCreated());
            String json = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("username", username, "password", "StrongPass123!"))))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            return objectMapper.readTree(json);
        }

        @Test
        void sdkEvaluateEndpoint_targeting_envScoping_cacheInvalidation_andSecurityControls() throws Exception {
            JsonNode userA = signupAndLogin("Alice", "alice@eval.com", "alice@eval.com");
            JsonNode userB = signupAndLogin("Bob", "bob@eval.com", "bob@eval.com");
            String jwtA = userA.get("token").asText();
            String projA = userA.get("projectId").asText();
            String jwtB = userB.get("token").asText();

            // User A creates a flag: enabled in DEVELOPMENT with targeting (country=IN & plan=premium), disabled in PRODUCTION
            mockMvc.perform(post("/api/projects/" + projA + "/flags")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "key": "new_dashboard",
                                      "name": "New Dashboard",
                                      "type": "boolean",
                                      "environments": [
                                        {
                                          "environment": "development",
                                          "enabled": true,
                                          "rolloutPercentage": 0,
                                          "rules": [
                                            {
                                              "matchType": "ALL",
                                              "conditions": [
                                                {"attribute": "country", "operator": "EQUALS", "value": "IN"},
                                                {"attribute": "plan", "operator": "EQUALS", "value": "premium"}
                                              ]
                                            }
                                          ]
                                        },
                                        {
                                          "environment": "production",
                                          "enabled": false,
                                          "rolloutPercentage": 0
                                        }
                                      ]
                                    }
                                    """))
                    .andExpect(status().isCreated());

            // Create DEVELOPMENT and PRODUCTION SDK keys for Project A
            String devKeyJson = mockMvc.perform(post("/api/projects/" + projA + "/api-keys")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Dev SDK\",\"environment\":\"development\",\"type\":\"client\"}"))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            String devKeyId = objectMapper.readTree(devKeyJson).get("id").asText();
            String devRawKey = objectMapper.readTree(devKeyJson).get("key").asText();

            String prodKeyJson = mockMvc.perform(post("/api/projects/" + projA + "/api-keys")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Prod SDK\",\"environment\":\"production\",\"type\":\"client\"}"))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            String prodRawKey = objectMapper.readTree(prodKeyJson).get("key").asText();

            // 1. Valid DEV SDK evaluation matching targeting rule -> enabled=true, TARGETING_MATCH
            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"userId":"user-123","attributes":{"country":"IN","plan":"premium"}}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.flagKey").value("new_dashboard"))
                    .andExpect(jsonPath("$.enabled").value(true))
                    .andExpect(jsonPath("$.value").value(true))
                    .andExpect(jsonPath("$.reason").value("TARGETING_MATCH"))
                    .andExpect(jsonPath("$.environment").value("development"));

            // 2. Non-matching user falls through to 0% rollout -> enabled=false, PERCENTAGE_ROLLOUT
            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"userId":"user-456","attributes":{"country":"US","plan":"free"}}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false))
                    .andExpect(jsonPath("$.reason").value("PERCENTAGE_ROLLOUT"));

            // 3. PROD SDK key evaluates strictly in PRODUCTION (disabled), even if caller sends extra environment field
            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", prodRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"userId":"user-123","environment":"development","attributes":{"country":"IN","plan":"premium"}}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false))
                    .andExpect(jsonPath("$.reason").value("FLAG_DISABLED"))
                    .andExpect(jsonPath("$.environment").value("production"));

            // 4. Missing flag returns safe fallback 200 FLAG_NOT_FOUND
            mockMvc.perform(post("/api/client/flags/does_not_exist/evaluate")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"user-123\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false))
                    .andExpect(jsonPath("$.reason").value("FLAG_NOT_FOUND"));

            // 5. Invalid SDK key -> 401; SDK key cannot mutate flags -> 403
            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", "invalid-sdk-key")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"user-123\"}"))
                    .andExpect(status().isUnauthorized());

            mockMvc.perform(post("/api/client/flags")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"key\":\"hack\",\"name\":\"Hack\",\"type\":\"boolean\"}"))
                    .andExpect(status().isForbidden());

            // 6. User B cannot update User A's flag -> 403; User A updating rollout invalidates cache
            mockMvc.perform(patch("/api/projects/" + projA + "/flags/new_dashboard")
                            .header("Authorization", "Bearer " + jwtB)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"description\":\"unauthorized\"}"))
                    .andExpect(status().isForbidden());

            // Invalid rollout percentage (>100) rejected with 400
            mockMvc.perform(patch("/api/projects/" + projA + "/flags/new_dashboard")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"environments":[{"environment":"development","enabled":true,"rolloutPercentage":150}]}
                                    """))
                    .andExpect(status().isBadRequest());

            // Update DEV rollout to 100% -> invalidates Redis flag cache -> user-456 now gets enabled=true!
            mockMvc.perform(patch("/api/projects/" + projA + "/flags/new_dashboard")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"environments":[{"environment":"development","enabled":true,"rolloutPercentage":100}]}
                                    """))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"user-456\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(true))
                    .andExpect(jsonPath("$.reason").value("PERCENTAGE_ROLLOUT"));

            // 7. Revoked SDK key is rejected with 401
            mockMvc.perform(delete("/api/projects/" + projA + "/api-keys/" + devKeyId)
                            .header("Authorization", "Bearer " + jwtA))
                    .andExpect(status().isNoContent());

            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", devRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"user-123\"}"))
                    .andExpect(status().isUnauthorized());

            // 8. Missing userId -> 400 with fieldErrors.userId; malformed JSON -> 400
            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", prodRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.userId").exists());

            mockMvc.perform(post("/api/client/flags/new_dashboard/evaluate")
                            .header("X-API-KEY", prodRawKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{bad json"))
                    .andExpect(status().isBadRequest());

            // 9. Duplicate environments in flag creation rejected with 400
            mockMvc.perform(post("/api/projects/" + projA + "/flags")
                            .header("Authorization", "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "key": "dup_env_flag",
                                      "name": "Dup Env",
                                      "type": "boolean",
                                      "environments": [
                                        {"environment": "development", "enabled": true},
                                        {"environment": "development", "enabled": false}
                                      ]
                                    }
                                    """))
                    .andExpect(status().isBadRequest());
        }
    }
}
