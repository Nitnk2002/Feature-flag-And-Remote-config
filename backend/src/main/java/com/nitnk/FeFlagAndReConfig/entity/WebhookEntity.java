package com.nitnk.FeFlagAndReConfig.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "webhooks")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebhookEntity {
    @Id
    private String id;

    @Indexed
    private String projectId;

    private String name;
    private String url;
    private String secret; // Optional HMAC-SHA256 signing secret
    private List<String> events; // e.g. ["flag.updated", "flag.created", "config.updated"]
    private boolean enabled = true;
    private String createdBy;

    @CreatedDate
    private LocalDateTime createdAt;
}
