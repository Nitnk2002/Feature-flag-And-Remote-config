package com.nitnk.FeFlagAndReConfig.repository;

import com.nitnk.FeFlagAndReConfig.entity.WebhookEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface WebhookRepository extends MongoRepository<WebhookEntity, String> {
    List<WebhookEntity> findByProjectIdOrderByCreatedAtDesc(String projectId);
    List<WebhookEntity> findByProjectIdAndEnabledTrue(String projectId);
}
