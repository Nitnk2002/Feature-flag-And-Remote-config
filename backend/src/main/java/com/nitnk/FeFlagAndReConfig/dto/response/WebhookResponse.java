package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.WebhookEntity;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Safe API projection for {@link WebhookEntity} that never exposes the HMAC signing secret.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebhookResponse {
    private String id;
    private String projectId;
    private String name;
    private String url;
    private boolean hasSecret;
    private List<String> events;
    private boolean enabled;
    private String createdBy;
    private LocalDateTime createdAt;

    public static WebhookResponse fromEntity(WebhookEntity entity) {
        return new WebhookResponse(
                entity.getId(),
                entity.getProjectId(),
                entity.getName(),
                entity.getUrl(),
                entity.getSecret() != null && !entity.getSecret().isBlank(),
                entity.getEvents(),
                entity.isEnabled(),
                entity.getCreatedBy(),
                entity.getCreatedAt()
        );
    }
}
