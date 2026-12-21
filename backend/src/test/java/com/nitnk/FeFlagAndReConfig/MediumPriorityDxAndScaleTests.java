package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.dto.request.FlagEvaluationRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.FlagEvaluationResponse;
import com.nitnk.FeFlagAndReConfig.dto.response.WebhookResponse;
import com.nitnk.FeFlagAndReConfig.entity.EnvironmentConfig;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.SegmentEntity;
import com.nitnk.FeFlagAndReConfig.entity.TargetingCondition;
import com.nitnk.FeFlagAndReConfig.entity.TargetingRule;
import com.nitnk.FeFlagAndReConfig.entity.WebhookEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.enums.EvaluationReason;
import com.nitnk.FeFlagAndReConfig.enums.MatchType;
import com.nitnk.FeFlagAndReConfig.enums.TargetingOperator;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import com.nitnk.FeFlagAndReConfig.repository.SegmentRepository;
import com.nitnk.FeFlagAndReConfig.repository.WebhookRepository;
import com.nitnk.FeFlagAndReConfig.services.FlagEvaluationService;
import com.nitnk.FeFlagAndReConfig.services.FlagStreamService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import com.nitnk.FeFlagAndReConfig.services.SegmentService;
import com.nitnk.FeFlagAndReConfig.services.WebhookService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediumPriorityDxAndScaleTests {

    @Mock
    private FeatureFlagRepository featureFlagRepository;

    @Mock
    private RedisService redisService;

    @Mock
    private SegmentRepository segmentRepository;

    @Mock
    private WebhookRepository webhookRepository;

    private FlagEvaluationService flagEvaluationService;
    private SegmentService segmentService;

    @BeforeEach
    void setUp() {
        segmentService = new SegmentService(segmentRepository);
        flagEvaluationService = new FlagEvaluationService(featureFlagRepository, redisService);
        flagEvaluationService.setSegmentService(segmentService);
    }

    @Test
    void scheduledRolloutBlocksBeforeEnableTimeAndAfterDisableTime() {
        EnvironmentConfig futureEnv = new EnvironmentConfig(Environment.PRODUCTION, true, null, null, null, 0, true);
        futureEnv.setScheduledEnableAt(LocalDateTime.now().plusHours(2));
        FeatureFlagEntity futureFlag = new FeatureFlagEntity();
        futureFlag.setKey("future-launch");
        futureFlag.setProjectId("proj-1");
        futureFlag.setEnvironments(List.of(futureEnv));

        when(redisService.get(any(), eq(EnvironmentConfig.class))).thenReturn(null);
        when(featureFlagRepository.findByKeyAndProjectId("future-launch", "proj-1")).thenReturn(futureFlag);

        FlagEvaluationResponse futureRes = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "future-launch", new FlagEvaluationRequest("user-1", Map.of()));
        assertFalse(futureRes.isEnabled());
        assertEquals(EvaluationReason.SCHEDULE_INACTIVE, futureRes.getReason());

        EnvironmentConfig expiredEnv = new EnvironmentConfig(Environment.PRODUCTION, true, null, null, null, 0, true);
        expiredEnv.setScheduledDisableAt(LocalDateTime.now().minusMinutes(5));
        FeatureFlagEntity expiredFlag = new FeatureFlagEntity();
        expiredFlag.setKey("expired-promo");
        expiredFlag.setProjectId("proj-1");
        expiredFlag.setEnvironments(List.of(expiredEnv));

        when(featureFlagRepository.findByKeyAndProjectId("expired-promo", "proj-1")).thenReturn(expiredFlag);

        FlagEvaluationResponse expiredRes = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "expired-promo", new FlagEvaluationRequest("user-1", Map.of()));
        assertFalse(expiredRes.isEnabled());
        assertEquals(EvaluationReason.SCHEDULE_INACTIVE, expiredRes.getReason());
    }

    @Test
    void prerequisiteFlagEnforcedAndCyclesFailSafely() {
        EnvironmentConfig baseOff = new EnvironmentConfig(Environment.PRODUCTION, false, null, null, null, 0, true);
        FeatureFlagEntity baseFlag = new FeatureFlagEntity();
        baseFlag.setKey("base-auth");
        baseFlag.setProjectId("proj-1");
        baseFlag.setEnvironments(List.of(baseOff));

        EnvironmentConfig childEnv = new EnvironmentConfig(Environment.PRODUCTION, true, null, null, null, 0, true);
        childEnv.setPrerequisiteFlagKeys(List.of("base-auth"));
        FeatureFlagEntity childFlag = new FeatureFlagEntity();
        childFlag.setKey("oauth-login");
        childFlag.setProjectId("proj-1");
        childFlag.setEnvironments(List.of(childEnv));

        when(redisService.get(any(), eq(EnvironmentConfig.class))).thenReturn(null);
        when(featureFlagRepository.findByKeyAndProjectId("base-auth", "proj-1")).thenReturn(baseFlag);
        when(featureFlagRepository.findByKeyAndProjectId("oauth-login", "proj-1")).thenReturn(childFlag);

        FlagEvaluationResponse blocked = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "oauth-login", new FlagEvaluationRequest("user-1", Map.of()));
        assertFalse(blocked.isEnabled());
        assertEquals(EvaluationReason.PREREQUISITE_FAILED, blocked.getReason());

        // Turn prerequisite ON -> child flag should now evaluate to enabled=true
        baseOff.setEnabled(true);
        FlagEvaluationResponse allowed = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "oauth-login", new FlagEvaluationRequest("user-1", Map.of()));
        assertTrue(allowed.isEnabled());
        assertEquals(EvaluationReason.DEFAULT, allowed.getReason());

        // Introduce cycle: base-auth -> oauth-login -> base-auth
        baseOff.setPrerequisiteFlagKeys(List.of("oauth-login"));
        FlagEvaluationResponse cyclic = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "oauth-login", new FlagEvaluationRequest("user-1", Map.of()));
        assertFalse(cyclic.isEnabled());
        assertEquals(EvaluationReason.PREREQUISITE_FAILED, cyclic.getReason());
    }

    @Test
    void reusableUserSegmentMatchesByUserIdAndAttributeRules() {
        EnvironmentConfig env = new EnvironmentConfig(Environment.PRODUCTION, true, 0, null, null, 0, false);
        env.setSegmentKeys(List.of("beta-testers"));
        FeatureFlagEntity flag = new FeatureFlagEntity();
        flag.setKey("ai-copilot");
        flag.setProjectId("proj-1");
        flag.setEnvironments(List.of(env));

        TargetingRule enterpriseIndiaRule = new TargetingRule();
        enterpriseIndiaRule.setMatchType(MatchType.ALL);
        enterpriseIndiaRule.setConditions(List.of(
                new TargetingCondition("plan", TargetingOperator.EQUALS, "enterprise"),
                new TargetingCondition("country", TargetingOperator.EQUALS, "IN")
        ));

        SegmentEntity segment = new SegmentEntity();
        segment.setProjectId("proj-1");
        segment.setKey("beta-testers");
        segment.setIncludedUserIds(List.of("vip-user-1"));
        segment.setRules(List.of(enterpriseIndiaRule));

        when(redisService.get(any(), eq(EnvironmentConfig.class))).thenReturn(null);
        when(featureFlagRepository.findByKeyAndProjectId("ai-copilot", "proj-1")).thenReturn(flag);
        when(segmentRepository.findByProjectIdAndKey("proj-1", "beta-testers")).thenReturn(Optional.of(segment));

        FlagEvaluationResponse vipMatch = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "ai-copilot", new FlagEvaluationRequest("vip-user-1", Map.of()));
        assertTrue(vipMatch.isEnabled());
        assertEquals(EvaluationReason.TARGETING_MATCH, vipMatch.getReason());

        FlagEvaluationResponse ruleMatch = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "ai-copilot",
                new FlagEvaluationRequest("user-99", Map.of("plan", "enterprise", "country", "IN")));
        assertTrue(ruleMatch.isEnabled());
        assertEquals(EvaluationReason.TARGETING_MATCH, ruleMatch.getReason());

        FlagEvaluationResponse nonMatch = flagEvaluationService.evaluate(
                "proj-1", Environment.PRODUCTION, "ai-copilot",
                new FlagEvaluationRequest("user-99", Map.of("plan", "free", "country", "US")));
        assertFalse(nonMatch.isEnabled());
        assertEquals(EvaluationReason.PERCENTAGE_ROLLOUT, nonMatch.getReason());
    }

    @Test
    void sseBrokerTracksSubscribersAndBroadcastsEvents() {
        FlagStreamService streamService = new FlagStreamService();
        SseEmitter emitter = streamService.subscribe("proj-1", Environment.PRODUCTION);
        assertNotNull(emitter);
        assertEquals(1, streamService.getActiveSubscriberCount("proj-1", Environment.PRODUCTION));
        assertEquals(0, streamService.getActiveSubscriberCount("proj-1", Environment.DEVELOPMENT));

        assertDoesNotThrow(() -> streamService.broadcastUpdate("proj-1", "flag.updated", "new-checkout"));
    }

    @Test
    void webhookServiceSignsPayloadDeterministicallyAndValidatesUrl() {
        WebhookService webhookService = new WebhookService(webhookRepository, new ObjectMapper());
        String sig1 = webhookService.signPayload("{\"event\":\"flag.updated\"}", "whsec_test_123");
        String sig2 = webhookService.signPayload("{\"event\":\"flag.updated\"}", "whsec_test_123");
        assertTrue(sig1.startsWith("sha256="));
        assertEquals(sig1, sig2);

        assertThrows(IllegalArgumentException.class, () ->
                webhookService.createWebhook("proj-1", "Bad", "ftp://invalid.local", null, null, "owner"));
        assertThrows(IllegalArgumentException.class, () ->
                webhookService.createWebhook("proj-1", "Loopback", "http://127.0.0.1:8080/internal", null, null, "owner"));
        assertThrows(IllegalArgumentException.class, () ->
                webhookService.createWebhook("proj-1", "Localhost", "http://localhost:27017", null, null, "owner"));
        assertThrows(IllegalArgumentException.class, () ->
                webhookService.createWebhook("proj-1", "Metadata", "http://169.254.169.254/latest/meta-data/", null, null, "owner"));
        assertThrows(IllegalArgumentException.class, () ->
                webhookService.createWebhook("proj-1", "PrivateNet", "http://10.0.0.1/admin", null, null, "owner"));

        WebhookEntity entity = new WebhookEntity();
        entity.setId("wh-1");
        entity.setProjectId("proj-1");
        entity.setName("Prod Slack");
        entity.setUrl("https://hooks.slack.com/services/T00/B00/XXX");
        entity.setSecret("whsec_super_secret");
        WebhookResponse dto = WebhookResponse.fromEntity(entity);
        assertTrue(dto.isHasSecret());
        assertEquals("https://hooks.slack.com/services/T00/B00/XXX", dto.getUrl());
    }
}
