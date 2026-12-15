package com.nitnk.FeFlagAndReConfig.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.entity.WebhookEntity;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.WebhookRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class WebhookService {

    private final WebhookRepository webhookRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public WebhookService(WebhookRepository webhookRepository, ObjectMapper objectMapper) {
        this.webhookRepository = webhookRepository;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public List<WebhookEntity> listWebhooks(String projectId) {
        return webhookRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    public WebhookEntity createWebhook(String projectId, String name, String url, String secret, List<String> events, String createdBy) {
        if (url == null || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            throw new IllegalArgumentException("Webhook URL must start with http:// or https://");
        }
        WebhookEntity webhook = new WebhookEntity();
        webhook.setProjectId(projectId);
        webhook.setName(name != null && !name.isBlank() ? name.trim() : "Webhook");
        webhook.setUrl(url.trim());
        webhook.setSecret(secret != null && !secret.isBlank() ? secret.trim() : null);
        webhook.setEvents(events != null && !events.isEmpty()
                ? events
                : List.of("flag.created", "flag.updated", "config.updated"));
        webhook.setEnabled(true);
        webhook.setCreatedBy(createdBy);
        webhook.setCreatedAt(LocalDateTime.now());
        return webhookRepository.save(webhook);
    }

    public void deleteWebhook(String projectId, String webhookId) {
        WebhookEntity existing = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook not found: " + webhookId));
        if (!projectId.equals(existing.getProjectId())) {
            throw new AccessDeniedException("Webhook does not belong to this project");
        }
        webhookRepository.delete(existing);
    }

    public void dispatchEventAsync(String projectId, String eventType, String resourceKey, String actor) {
        List<WebhookEntity> hooks = webhookRepository.findByProjectIdAndEnabledTrue(projectId);
        if (hooks == null || hooks.isEmpty()) {
            return;
        }
        for (WebhookEntity hook : hooks) {
            if (hook.getEvents() != null && !hook.getEvents().isEmpty() && !hook.getEvents().contains(eventType)) {
                continue;
            }
            CompletableFuture.runAsync(() -> sendWebhook(hook, eventType, resourceKey, actor));
        }
    }

    public String signPayload(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign webhook payload", e);
        }
    }

    private void sendWebhook(WebhookEntity hook, String eventType, String resourceKey, String actor) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("event", eventType);
            body.put("projectId", hook.getProjectId());
            body.put("key", resourceKey);
            body.put("actor", actor);
            body.put("timestamp", Instant.now().toString());
            // Slack / Discord compatible summary text
            body.put("text", "[FlagFlow] " + eventType + " on `" + resourceKey + "` by " + actor);

            String json = objectMapper.writeValueAsString(body);
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(hook.getUrl()))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("X-FlagFlow-Event", eventType)
                    .POST(HttpRequest.BodyPublishers.ofString(json));

            if (hook.getSecret() != null && !hook.getSecret().isBlank()) {
                reqBuilder.header("X-FlagFlow-Signature", signPayload(json, hook.getSecret()));
            }

            HttpResponse<String> res = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            log.debug("Webhook '{}' delivered {} -> HTTP {}", hook.getName(), eventType, res.statusCode());
        } catch (Exception e) {
            log.warn("Webhook '{}' delivery failed for {}: {}", hook.getName(), eventType, e.getMessage());
        }
    }
}
