package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.dto.response.WebhookResponse;
import com.nitnk.FeFlagAndReConfig.entity.WebhookEntity;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.WebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/projects/{projectId}/webhooks")
@Tag(name = "Webhooks", description = "Outbound Slack, Discord, and custom HTTP webhooks for flag & config events")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class WebhookController {

    private final WebhookService webhookService;
    private final AuthorizationService authorizationService;

    public WebhookController(WebhookService webhookService, AuthorizationService authorizationService) {
        this.webhookService = webhookService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "List project webhooks")
    @GetMapping
    public ResponseEntity<List<WebhookResponse>> listWebhooks(@PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        List<WebhookResponse> response = webhookService.listWebhooks(projectId).stream()
                .map(WebhookResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(response);
    }

    @SuppressWarnings("unchecked")
    @Operation(summary = "Register a new outbound webhook (ADMIN/OWNER only)")
    @PostMapping
    public ResponseEntity<WebhookResponse> createWebhook(
            @PathVariable String projectId,
            @RequestBody Map<String, Object> payload) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        String name = (String) payload.get("name");
        String url = (String) payload.get("url");
        String secret = (String) payload.get("secret");
        List<String> events = (List<String>) payload.get("events");
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth != null ? auth.getName() : "system";
        WebhookEntity created = webhookService.createWebhook(projectId, name, url, secret, events, actor);
        return new ResponseEntity<>(WebhookResponse.fromEntity(created), HttpStatus.CREATED);
    }

    @Operation(summary = "Delete a webhook (ADMIN/OWNER only)")
    @DeleteMapping("/{webhookId}")
    public ResponseEntity<Map<String, String>> deleteWebhook(
            @PathVariable String projectId,
            @PathVariable String webhookId) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        webhookService.deleteWebhook(projectId, webhookId);
        return ResponseEntity.ok(Map.of("message", "Webhook deleted"));
    }
}
