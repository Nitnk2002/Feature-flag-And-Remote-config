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
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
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
import java.util.Locale;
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
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public List<WebhookEntity> listWebhooks(String projectId) {
        return webhookRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    public WebhookEntity createWebhook(String projectId, String name, String url, String secret, List<String> events, String createdBy) {
        String sanitizedUrl = validateWebhookUrl(url);
        WebhookEntity webhook = new WebhookEntity();
        webhook.setProjectId(projectId);
        webhook.setName(name != null && !name.isBlank() ? name.trim() : "Webhook");
        webhook.setUrl(sanitizedUrl);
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

    /**
     * Validates webhook destination URLs against SSRF targets (loopback, private, link-local,
     * multicast, and internal hostnames). Checked both on creation and prior to outbound dispatch.
     */
    public String validateWebhookUrl(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must start with http:// or https://");
        }
        String trimmed = url.trim();
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            throw new IllegalArgumentException("Webhook URL must start with http:// or https://");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid webhook URL format", e);
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Webhook URL must not contain userinfo credentials");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must include a valid host");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerHost.equals("localhost") || lowerHost.endsWith(".localhost")
                || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")) {
            throw new IllegalArgumentException("Webhook URL cannot target local or internal hosts");
        }
        try {
            for (InetAddress addr : InetAddress.getAllByName(host)) {
                if (isDisallowedAddress(addr)) {
                    throw new IllegalArgumentException("Webhook URL cannot target private, loopback, or link-local IP addresses");
                }
            }
        } catch (UnknownHostException ignored) {
            // Host could not be resolved at registration time (e.g. offline test); dispatch re-checks before connecting.
        }
        return trimmed;
    }

    private boolean isDisallowedAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress() || addr.isMulticastAddress()) {
            return true;
        }
        byte[] raw = addr.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            // 0.0.0.0/8 ("this network") and 100.64.0.0/10 (CGNAT)
            if (b0 == 0 || (b0 == 100 && b1 >= 64 && b1 <= 127)) {
                return true;
            }
        } else if (raw.length == 16) {
            int firstByte = raw[0] & 0xFF;
            // Unique local IPv6 (fc00::/7)
            if ((firstByte & 0xFE) == 0xFC) {
                return true;
            }
        }
        return false;
    }

    private void sendWebhook(WebhookEntity hook, String eventType, String resourceKey, String actor) {
        try {
            String targetUrl = validateWebhookUrl(hook.getUrl());
            InetAddress[] resolved = InetAddress.getAllByName(URI.create(targetUrl).getHost());
            for (InetAddress addr : resolved) {
                if (isDisallowedAddress(addr)) {
                    throw new IllegalArgumentException("Blocked webhook dispatch to disallowed address");
                }
            }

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
                    .uri(URI.create(targetUrl))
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
