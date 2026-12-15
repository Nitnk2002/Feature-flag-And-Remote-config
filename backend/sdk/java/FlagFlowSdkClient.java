package dev.flagflow.sdk;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zero-dependency Java 17+ FlagFlow Client SDK.
 * Features:
 *  - Local in-memory TTL cache for evaluated flags & ETag / If-None-Match conditional polling
 *  - Single-round-trip bulk evaluation via POST /api/client/flags/evaluate-all
 *  - Safe fallback defaults when network or backend is unavailable
 */
public class FlagFlowSdkClient {

    private final String baseUrl;
    private final String apiKey;
    private final long cacheTtlMs;
    private final HttpClient httpClient;

    private final Map<String, CachedEntry<Boolean>> flagCache = new ConcurrentHashMap<>();
    private volatile String flagsEtag;
    private volatile String lastFlagsJson = "[]";

    public FlagFlowSdkClient(String baseUrl, String apiKey) {
        this(baseUrl, apiKey, 30_000L);
    }

    public FlagFlowSdkClient(String baseUrl, String apiKey, long cacheTtlMs) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.cacheTtlMs = cacheTtlMs;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * Evaluates a single flag for a userId with in-memory TTL caching and safe fallback.
     */
    public boolean isEnabled(String flagKey, String userId, boolean fallback) {
        return isEnabled(flagKey, userId, Collections.emptyMap(), fallback);
    }

    public boolean isEnabled(String flagKey, String userId, Map<String, Object> attributes, boolean fallback) {
        String cacheKey = flagKey + ":" + userId + ":" + attributes.hashCode();
        CachedEntry<Boolean> cached = flagCache.get(cacheKey);
        if (cached != null && !cached.isExpired()) {
            return cached.value;
        }

        try {
            String body = buildEvaluationJson(userId, attributes);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/client/flags/" + flagKey + "/evaluate"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("X-API-KEY", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                boolean enabled = extractBooleanField(response.body(), "enabled", fallback);
                flagCache.put(cacheKey, new CachedEntry<>(enabled, System.currentTimeMillis() + cacheTtlMs));
                return enabled;
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
        return fallback;
    }

    /**
     * Calls POST /api/client/flags/evaluate-all and returns the raw JSON bundle of all flags & configs.
     */
    public String evaluateAllRaw(String userId, Map<String, Object> attributes) throws IOException, InterruptedException {
        String body = buildEvaluationJson(userId, attributes != null ? attributes : Collections.emptyMap());
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/client/flags/evaluate-all"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("X-API-KEY", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("FlagFlow evaluateAll failed with HTTP " + response.statusCode());
        }
        return response.body();
    }

    /**
     * Conditional GET /api/client/flags using ETag / If-None-Match.
     * Returns the cached JSON payload on HTTP 304 Not Modified.
     */
    public String fetchFlagsWithEtag() throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/client/flags"))
                .timeout(Duration.ofSeconds(5))
                .header("X-API-KEY", apiKey)
                .GET();

        if (flagsEtag != null) {
            builder.header("If-None-Match", flagsEtag);
        }

        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 304) {
            return lastFlagsJson;
        }
        if (response.statusCode() != 200) {
            throw new IOException("FlagFlow fetchFlags failed with HTTP " + response.statusCode());
        }
        response.headers().firstValue("ETag").ifPresent(tag -> this.flagsEtag = tag);
        this.lastFlagsJson = response.body();
        return lastFlagsJson;
    }

    public void clearCache() {
        flagCache.clear();
        flagsEtag = null;
    }

    private String buildEvaluationJson(String userId, Map<String, Object> attributes) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"userId\":\"").append(escapeJson(userId)).append("\",\"attributes\":{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(escapeJson(entry.getKey())).append("\":");
            Object val = entry.getValue();
            if (val == null) {
                sb.append("null");
            } else if (val instanceof Number || val instanceof Boolean) {
                sb.append(val);
            } else {
                sb.append("\"").append(escapeJson(val.toString())).append("\"");
            }
        }
        sb.append("}}");
        return sb.toString();
    }

    private boolean extractBooleanField(String json, String field, boolean fallback) {
        Matcher matcher = Pattern.compile("\"" + field + "\"\\s*:\\s*(true|false)").matcher(json);
        return matcher.find() ? Boolean.parseBoolean(matcher.group(1)) : fallback;
    }

    private String escapeJson(String input) {
        return input.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record CachedEntry<T>(T value, long expiresAtMs) {
        boolean isExpired() {
            return System.currentTimeMillis() >= expiresAtMs;
        }
    }
}
