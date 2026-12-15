package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.enums.Environment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Real-time Server-Sent Events (SSE) broker pushing flag/config updates
 * to connected SDK clients scoped by (projectId, environment).
 */
@Service
@Slf4j
public class FlagStreamService {

    private static final long STREAM_TIMEOUT_MS = 30L * 60L * 1000L; // 30 minutes
    private final Map<String, Set<SseEmitter>> channels = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String projectId, Environment environment) {
        String channelKey = channelKey(projectId, environment);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        channels.computeIfAbsent(channelKey, k -> new CopyOnWriteArraySet<>()).add(emitter);

        Runnable cleanup = () -> removeEmitter(channelKey, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        try {
            Map<String, Object> connectedPayload = new LinkedHashMap<>();
            connectedPayload.put("event", "connected");
            connectedPayload.put("environment", environment.getValue());
            connectedPayload.put("timestamp", Instant.now().toString());
            emitter.send(SseEmitter.event().name("connected").data(connectedPayload));
        } catch (IOException e) {
            cleanup.run();
        }
        return emitter;
    }

    public void broadcastUpdate(String projectId, String eventType, String resourceKey) {
        for (Environment env : Environment.values()) {
            broadcastToChannel(projectId, env, eventType, resourceKey);
        }
    }

    public void broadcastToChannel(String projectId, Environment environment, String eventType, String resourceKey) {
        String channelKey = channelKey(projectId, environment);
        Set<SseEmitter> subscribers = channels.get(channelKey);
        if (subscribers == null || subscribers.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", eventType);
        payload.put("key", resourceKey);
        payload.put("environment", environment.getValue());
        payload.put("timestamp", Instant.now().toString());

        for (SseEmitter emitter : subscribers) {
            try {
                emitter.send(SseEmitter.event().name(eventType).data(payload));
            } catch (IOException e) {
                removeEmitter(channelKey, emitter);
            }
        }
    }

    public int getActiveSubscriberCount(String projectId, Environment environment) {
        Set<SseEmitter> subscribers = channels.get(channelKey(projectId, environment));
        return subscribers != null ? subscribers.size() : 0;
    }

    private void removeEmitter(String channelKey, SseEmitter emitter) {
        Set<SseEmitter> subscribers = channels.get(channelKey);
        if (subscribers != null) {
            subscribers.remove(emitter);
            if (subscribers.isEmpty()) {
                channels.remove(channelKey);
            }
        }
    }

    private String channelKey(String projectId, Environment environment) {
        return projectId + ":" + environment.name();
    }
}
