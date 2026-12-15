package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import com.nitnk.FeFlagAndReConfig.services.FlagEvaluationService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductionOpsObservabilityTests {

    @Mock
    private FeatureFlagRepository featureFlagRepository;

    @Mock
    private RedisService redisService;

    @Test
    void evaluationMetricsRecordLatencyEvaluationsAndCacheHitMissRatio() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        FlagEvaluationService service = new FlagEvaluationService(featureFlagRepository, redisService);
        service.setMeterRegistry(registry);

        EnvironmentConfig envCfg = new EnvironmentConfig(Environment.PRODUCTION, true, null, null, null, 0, true);
        FeatureFlagEntity flag = new FeatureFlagEntity();
        flag.setKey("checkout-v2");
        flag.setProjectId("proj-1");
        flag.setEnvironments(List.of(envCfg));

        // 1st call: Redis miss -> MongoDB load
        when(redisService.get(any(), eq(EnvironmentConfig.class))).thenReturn(null).thenReturn(envCfg);
        when(featureFlagRepository.findByKeyAndProjectId("checkout-v2", "proj-1")).thenReturn(flag);

        service.evaluate("proj-1", Environment.PRODUCTION, "checkout-v2", new FlagEvaluationRequest("u1", Map.of()));
        // 2nd call: Redis hit
        service.evaluate("proj-1", Environment.PRODUCTION, "checkout-v2", new FlagEvaluationRequest("u1", Map.of()));

        assertEquals(2.0, registry.counter(
                "flagflow.evaluations.total",
                "environment", "production",
                "reason", "DEFAULT",
                "enabled", "true"
        ).count());
        assertEquals(1.0, registry.counter("flagflow.cache.misses", "cache", "flag_config").count());
        assertEquals(1.0, registry.counter("flagflow.cache.hits", "cache", "flag_config").count());
        assertEquals(2L, registry.timer("flagflow.evaluations.latency", "environment", "production").count());
    }
}
