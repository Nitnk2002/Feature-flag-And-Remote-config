package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.controller.DashboardController;
import com.nitnk.FeFlagAndReConfig.controller.FeatureFlagController;
import com.nitnk.FeFlagAndReConfig.controller.SdkController;
import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.CachedApiKey;
import com.nitnk.FeFlagAndReConfig.dto.response.DashboardStatsResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.PageResponse;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.EvaluationReason;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.repository.ApiKeyRepository;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import com.nitnk.FeFlagAndReConfig.services.*;
import com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator;
import com.nitnk.FeFlagAndReConfig.utils.PaginationUtil;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class Phase8PerformanceAndScalabilityTests {

    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private SetOperations<String, String> setOps;
    @Mock private ApiKeyRepository apiKeyRepository;
    @Mock private RedisService redisService;
    @Mock private FilterChain filterChain;
    @Mock private FeatureFlagService featureFlagService;
    @Mock private RemoteConfigService remoteConfigService;
    @Mock private AuthorizationService authorizationService;
    @Mock private UserRepository userRepository;
    @Mock private FlagEvaluationService flagEvaluationService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 8.1 PAGINATION ====================

    @Test
    void paginationUtil_enforcesDefaults_maxPageSize_stableSort_andRejectsInvalidParams() {
        Pageable defaultPage = PaginationUtil.createPageable(null, null, Sort.by(Sort.Direction.DESC, "createdAt"));
        assertEquals(0, defaultPage.getPageNumber());
        assertEquals(PaginationUtil.DEFAULT_SIZE, defaultPage.getPageSize());
        assertNotNull(defaultPage.getSort().getOrderFor("createdAt"));
        assertNotNull(defaultPage.getSort().getOrderFor("_id"));

        // Clamp excessive size to MAX_SIZE (100)
        Pageable clamped = PaginationUtil.createPageable(1, 500, Sort.by(Sort.Direction.DESC, "createdAt"));
        assertEquals(1, clamped.getPageNumber());
        assertEquals(PaginationUtil.MAX_SIZE, clamped.getPageSize());

        // Reject invalid values
        assertThrows(IllegalArgumentException.class, () -> PaginationUtil.createPageable(-1, 10, Sort.unsorted()));
        assertThrows(IllegalArgumentException.class, () -> PaginationUtil.createPageable(0, 0, Sort.unsorted()));
        assertThrows(IllegalArgumentException.class, () -> PaginationUtil.createPageable(0, -5, Sort.unsorted()));
    }

    @Test
    void paginatedFlags_preservesTenantIsolation_andReturnsConsistentMetadata() {
        FeatureFlagController controller = new FeatureFlagController(featureFlagService, authorizationService);

        FeatureFlagEntity flag = new FeatureFlagEntity();
        flag.setId("f1");
        flag.setKey("dark_mode");
        flag.setProjectId("proj-1");

        Pageable expectedPageable = PaginationUtil.createPageable(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(featureFlagService.getAllByProjectId(eq("proj-1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(flag), expectedPageable, 25));

        var res = controller.getFlags("proj-1", 0, 10);
        assertEquals(200, res.getStatusCode().value());
        PageResponse<?> body = res.getBody();
        assertNotNull(body);
        assertEquals(1, body.getContent().size());
        assertEquals(0, body.getPage());
        assertEquals(10, body.getSize());
        assertEquals(25, body.getTotalElements());
        assertEquals(3, body.getTotalPages());
        assertTrue(body.isFirst());
        assertFalse(body.isLast());

        // Cross-tenant access rejected
        when(authorizationService.verifyProjectAccess("other-proj"))
                .thenThrow(new AccessDeniedException("Access denied"));
        assertThrows(AccessDeniedException.class, () -> controller.getFlags("other-proj", 0, 10));
    }

    // ==================== 8.2 SDK RATE LIMITING ====================

    @Test
    @SuppressWarnings("unchecked")
    void rateLimit_enforcesLimit_returns429WithHeaders_andIsolatesProjects() throws Exception {
        Map<String, AtomicLong> counters = new ConcurrentHashMap<>();
        when(redisTemplate.execute(any(org.springframework.data.redis.core.script.RedisScript.class), anyList(), any()))
                .thenAnswer(inv -> {
                    List<String> keys = inv.getArgument(1);
                    return counters.computeIfAbsent(keys.get(0), k -> new AtomicLong(0)).incrementAndGet();
                });

        RateLimitService rateLimitService = new RateLimitService(redisTemplate, 2L, 60L);
        ApiKeyFilter filter = new ApiKeyFilter(apiKeyRepository, redisService, rateLimitService);

        String rawKeyA = ApiKeyGenerator.generateApiKey(Environment.PRODUCTION);
        String hashA = ApiKeyGenerator.hashApiKey(rawKeyA);
        CachedApiKey cachedA = new CachedApiKey("key-A", "proj-A", Environment.PRODUCTION, "client", false);
        when(redisService.get(ApiKeyService.cacheKey(hashA), CachedApiKey.class)).thenReturn(cachedA);

        String rawKeyB = ApiKeyGenerator.generateApiKey(Environment.PRODUCTION);
        String hashB = ApiKeyGenerator.hashApiKey(rawKeyB);
        CachedApiKey cachedB = new CachedApiKey("key-B", "proj-B", Environment.PRODUCTION, "client", false);
        when(redisService.get(ApiKeyService.cacheKey(hashB), CachedApiKey.class)).thenReturn(cachedB);

        // Project A: first 2 requests succeed with rate-limit headers
        for (int i = 1; i <= 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/client/flags/f1/evaluate");
            req.addHeader("X-API-KEY", rawKeyA);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, filterChain);
            assertEquals(200, res.getStatus());
            assertEquals("2", res.getHeader("X-RateLimit-Limit"));
            assertEquals(String.valueOf(2 - i), res.getHeader("X-RateLimit-Remaining"));
            assertNotNull(res.getHeader("X-RateLimit-Reset"));
        }

        // Project A: 3rd request blocked with HTTP 429 and Retry-After
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/client/flags/f1/evaluate");
        blockedReq.addHeader("X-API-KEY", rawKeyA);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, filterChain);
        assertEquals(429, blockedRes.getStatus());
        assertEquals("0", blockedRes.getHeader("X-RateLimit-Remaining"));
        assertNotNull(blockedRes.getHeader("Retry-After"));

        // Verify raw API key is NEVER used as a Redis key
        assertTrue(counters.keySet().stream().noneMatch(k -> k.contains(rawKeyA)));

        // Project B is completely unaffected by Project A's exhaustion
        MockHttpServletRequest reqB = new MockHttpServletRequest("POST", "/api/client/flags/f1/evaluate");
        reqB.addHeader("X-API-KEY", rawKeyB);
        MockHttpServletResponse resB = new MockHttpServletResponse();
        filter.doFilter(reqB, resB, filterChain);
        assertEquals(200, resB.getStatus());
        assertEquals("1", resB.getHeader("X-RateLimit-Remaining"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rateLimit_failsOpenSafelyWhenRedisIsUnavailable_andRejectsInvalidConfig() {
        assertThrows(IllegalArgumentException.class, () -> new RateLimitService(redisTemplate, 0L, 60L));
        assertThrows(IllegalArgumentException.class, () -> new RateLimitService(redisTemplate, 10L, 0L));

        when(redisTemplate.execute(any(org.springframework.data.redis.core.script.RedisScript.class), anyList(), any()))
                .thenThrow(new RuntimeException("Redis connection refused"));
        RateLimitService rateLimitService = new RateLimitService(redisTemplate, 10L, 60L);

        RateLimitService.RateLimitResult result = rateLimitService.checkSdkRateLimit("proj-1", "key-1");
        assertTrue(result.allowed(), "Rate limiter should fail open on Redis outage");
        assertEquals(10L, result.limit());
    }

    // ==================== 8.3 EVALUATION ANALYTICS ====================

    @Test
    @SuppressWarnings("unchecked")
    void analytics_aggregatesTotalsDailyFlagEnabledDisabledAndConnectedSdks() {
        Map<String, AtomicLong> counters = new ConcurrentHashMap<>();
        Map<String, Set<String>> sets = new ConcurrentHashMap<>();

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(redisTemplate.execute(eq(EvaluationAnalyticsService.ATOMIC_INCR_EXPIRE_SCRIPT), anyList(), anyString()))
                .thenAnswer(inv -> {
                    List<String> keys = inv.getArgument(1);
                    return counters.computeIfAbsent(keys.get(0), k -> new AtomicLong(0)).incrementAndGet();
                });
        when(redisTemplate.execute(eq(EvaluationAnalyticsService.ATOMIC_SADD_EXPIRE_SCRIPT), anyList(), anyString(), anyString()))
                .thenAnswer(inv -> {
                    List<String> keys = inv.getArgument(1);
                    String member = inv.getArgument(2);
                    Set<String> set = sets.computeIfAbsent(keys.get(0), k -> ConcurrentHashMap.newKeySet());
                    return set.add(member) ? 1L : 0L;
                });
        when(valueOps.get(anyString())).thenAnswer(inv -> {
            AtomicLong v = counters.get((String) inv.getArgument(0));
            return v != null ? String.valueOf(v.get()) : null;
        });
        when(setOps.size(anyString())).thenAnswer(inv -> {
            Set<String> set = sets.get((String) inv.getArgument(0));
            return set != null ? (long) set.size() : 0L;
        });

        EvaluationAnalyticsService analytics = new EvaluationAnalyticsService(redisTemplate);
        analytics.recordEvaluation("proj-1", Environment.PRODUCTION, "dark_mode", true, "sdk-key-1");
        analytics.recordEvaluation("proj-1", Environment.PRODUCTION, "dark_mode", true, "sdk-key-1");
        analytics.recordEvaluation("proj-1", Environment.PRODUCTION, "dark_mode", false, "sdk-key-2");

        assertEquals(3L, analytics.getTotalEvaluations("proj-1"));
        assertEquals(3L, analytics.getEvaluationsToday("proj-1"));
        assertEquals(2L, analytics.getConnectedSdksToday("proj-1"));

        EvaluationAnalyticsService.FlagAnalytics flagStats =
                analytics.getFlagAnalytics("proj-1", Environment.PRODUCTION, "dark_mode");
        assertEquals(3L, flagStats.total());
        assertEquals(2L, flagStats.enabled());
        assertEquals(1L, flagStats.disabled());

        String today = LocalDate.now(ZoneOffset.UTC).toString();
        assertTrue(counters.containsKey(EvaluationAnalyticsService.dailyKey("proj-1", today)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void analyticsFailure_doesNotBreakFlagEvaluation() {
        when(redisTemplate.execute(any(org.springframework.data.redis.core.script.RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RuntimeException("Redis down"));
        EvaluationAnalyticsService brokenAnalytics = new EvaluationAnalyticsService(redisTemplate);

        SdkController sdkController = new SdkController(
                featureFlagService, remoteConfigService, flagEvaluationService, brokenAnalytics);

        FlagEvaluationResponse evalResponse = new FlagEvaluationResponse(
                "checkout", true, true, EvaluationReason.DEFAULT, Environment.PRODUCTION);
        when(flagEvaluationService.evaluate(eq("proj-1"), eq(Environment.PRODUCTION), eq("checkout"), any()))
                .thenReturn(evalResponse);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/client/flags/checkout/evaluate");
        req.setAttribute(ApiKeyFilter.ATTR_PROJECT_ID, "proj-1");
        req.setAttribute(ApiKeyFilter.ATTR_ENVIRONMENT, Environment.PRODUCTION);
        req.setAttribute(ApiKeyFilter.ATTR_API_KEY_ID, "key-1");

        var response = sdkController.evaluateFlag("checkout", new FlagEvaluationRequest("user-1", null), req);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isEnabled());
    }

    // ==================== 8.4 REAL DASHBOARD METRICS ====================

    @Test
    void dashboardStats_usesIndexedCountsAndRealAnalytics_withoutLoadingCollections() {
        EvaluationAnalyticsService analytics = mock(EvaluationAnalyticsService.class);
        DashboardController controller = new DashboardController(
                featureFlagService, remoteConfigService, authorizationService, userRepository, analytics);

        ProjectEntity project = new ProjectEntity();
        project.setId("proj-1");
        project.setOrgId("org-1");

        when(authorizationService.verifyProjectAccess("proj-1")).thenReturn(project);
        when(featureFlagService.countByProjectId("proj-1")).thenReturn(12L);
        when(featureFlagService.countActiveByProjectId("proj-1")).thenReturn(7L);
        when(remoteConfigService.countByProjectId("proj-1")).thenReturn(5L);
        when(analytics.getEvaluationsToday("proj-1")).thenReturn(1450L);
        when(analytics.getConnectedSdksToday("proj-1")).thenReturn(3L);
        when(userRepository.countByOrgId("org-1")).thenReturn(4L);

        var res = controller.getStats("proj-1");
        assertEquals(200, res.getStatusCode().value());
        DashboardStatsResponse stats = res.getBody();
        assertNotNull(stats);
        assertEquals(12L, stats.getTotalFlags());
        assertEquals(7L, stats.getActiveFlags());
        assertEquals(5L, stats.getTotalConfigs());
        assertEquals(1450L, stats.getEvaluationsToday());
        assertEquals(3L, stats.getConnectedSdks());
        assertEquals(4L, stats.getTeamMembers());

        // Confirm full collections were NEVER loaded into memory
        verify(featureFlagService, never()).getAllByProjectId(anyString());
        verify(remoteConfigService, never()).getAllByProjectId(anyString());
    }

    @Test
    void pagination_handlesEmptyAndOutOfRangePagesCleanly() {
        FeatureFlagController controller = new FeatureFlagController(featureFlagService, authorizationService);
        Pageable outOfRange = PaginationUtil.createPageable(5, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(featureFlagService.getAllByProjectId(eq("proj-1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.emptyList(), outOfRange, 2));

        var res = controller.getFlags("proj-1", 5, 20);
        assertEquals(200, res.getStatusCode().value());
        PageResponse<?> body = res.getBody();
        assertNotNull(body);
        assertTrue(body.getContent().isEmpty());
        assertEquals(5, body.getPage());
        assertEquals(2, body.getTotalElements());
        assertEquals(1, body.getTotalPages());
        assertTrue(body.isLast());
    }
}
