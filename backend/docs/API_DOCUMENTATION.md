# FlagFlow — Complete API Documentation

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI 3 JSON**: `http://localhost:8080/v3/api-docs`
- **Base URL (local)**: `http://localhost:8080`

---

## 1. Authentication

FlagFlow separates management APIs (Control Plane) from SDK APIs (Data Plane):

### A. Dashboard / Management APIs (`bearerAuth`)
- **Header**: `Authorization: Bearer <JWT_TOKEN>`
- **Flow**: Register via `POST /api/auth/signup` (creates a `VIEWER` user + isolated org + default project; client-supplied roles are ignored) → log in via `POST /api/auth/login` to obtain a JWT.
- **Authorization**: Every `/api/projects/**` endpoint verifies the authenticated user belongs to the target organization or project (`AuthorizationService`). Cross-tenant access returns `403 Forbidden`; invalid/expired JWTs return `401 Unauthorized`.

### B. SDK / Client APIs (`apiKeyAuth`)
- **Header**: `X-API-KEY: <YOUR_API_KEY>`
- **Lifecycle**:
  1. Create a key via `POST /api/projects/{projectId}/api-keys`. The raw key (e.g. `ff_prod_...`) is returned **once** — store it securely (e.g. environment variable or secrets manager).
  2. MongoDB stores only the **SHA-256 hash** (`keyHash`) and a non-secret 12-character `keyPrefix`. `GET /api-keys` returns only `keyPreview` (`ff_prod_aB3d****`).
  3. Rotate via `POST /api/projects/{projectId}/api-keys/{id}/rotate` (evicts old hash from Redis and returns the new key once without exposing the old key).
  4. Revoke via `DELETE /api/projects/{projectId}/api-keys/{id}` (evicts Redis cache and deletes from MongoDB).
- **Permissions**: Read-only (`GET`, `HEAD`, and read-only `POST /api/client/flags/{flagKey}/evaluate`). SDK keys are strictly scoped to one `projectId` and one `environment` and can **never** access `/api/projects/**`.

---

## 2. Complete Endpoint Inventory (27 Endpoints)

| Tag | Method | Path | Auth | Success Status |
| :--- | :---: | :--- | :---: | :---: |
| Authentication | `POST` | `/api/auth/signup` | Public | `201` |
| Authentication | `POST` | `/api/auth/login` | Public | `200` |
| Projects | `GET` | `/api/projects/org/{orgId}?page=&size=` | JWT | `200` (`PageResponse`) |
| Projects | `POST` | `/api/projects/org/{orgId}` | JWT | `201` |
| Feature Flags | `GET` | `/api/projects/{projectId}/flags?page=&size=` | JWT | `200` (`PageResponse`) |
| Feature Flags | `GET` | `/api/projects/{projectId}/flags/{key}` | JWT | `200` |
| Feature Flags | `POST` | `/api/projects/{projectId}/flags` | JWT | `201` |
| Feature Flags | `PUT` | `/api/projects/{projectId}/flags/{key}` | JWT | `200` |
| Feature Flags | `PATCH` | `/api/projects/{projectId}/flags/{key}` | JWT | `200` |
| Feature Flags | `DELETE` | `/api/projects/{projectId}/flags/{key}` | JWT | `204` |
| Feature Flags | `POST` | `/api/projects/{projectId}/flags/{key}/evaluate` | JWT | `200` (Dashboard counter preview) |
| Remote Configurations | `GET` | `/api/projects/{projectId}/remote-configs?page=&size=` | JWT | `200` (`PageResponse`) |
| Remote Configurations | `POST` | `/api/projects/{projectId}/remote-configs` | JWT | `201` |
| Remote Configurations | `PUT` | `/api/projects/{projectId}/remote-configs/{key}` | JWT | `200` |
| Remote Configurations | `PATCH` | `/api/projects/{projectId}/remote-configs/{key}` | JWT | `200` |
| Remote Configurations | `DELETE` | `/api/projects/{projectId}/remote-configs/{id}` | JWT | `204` |
| API Key Management | `GET` | `/api/projects/{projectId}/api-keys?page=&size=` | JWT | `200` (`PageResponse`, masked) |
| API Key Management | `POST` | `/api/projects/{projectId}/api-keys` | JWT | `201` (raw key once) |
| API Key Management | `POST` | `/api/projects/{projectId}/api-keys/{id}/rotate` | JWT | `200` (new raw key once) |
| API Key Management | `DELETE` | `/api/projects/{projectId}/api-keys/{id}` | JWT | `204` |
| SDK / Client APIs | `POST` | `/api/client/flags/{flagKey}/evaluate` | `X-API-KEY` | `200` (Deterministic eval) |
| SDK / Client APIs | `GET` | `/api/client/flags` | `X-API-KEY` | `200` |
| SDK / Client APIs | `GET` | `/api/client/flags/{key}` | `X-API-KEY` | `200` |
| SDK / Client APIs | `GET` | `/api/client/configs` | `X-API-KEY` | `200` |
| SDK / Client APIs | `GET` | `/api/client/configs/{key}` | `X-API-KEY` | `200` |
| Audit Logs | `GET` | `/api/projects/{projectId}/audit-logs?page=&size=` | JWT | `200` (`PageResponse`) |
| Dashboard / Analytics | `GET` | `/api/projects/{projectId}/dashboard/stats` | JWT | `200` |

---

## 3. Pagination (`PageResponse<T>`)

All 5 management list endpoints return:
```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true
}
```
- **Defaults**: `page=0`, `size=20`
- **Maximum size**: `100` (larger values are clamped to `100`)
- **Stable sort**: `createdAt DESC, _id DESC` (`timestamp DESC, _id DESC` for audit logs)
- **Invalid params**: `page < 0` or `size <= 0` returns `400 Bad Request`

---

## 4. Feature Flag Evaluation (`POST /api/client/flags/{flagKey}/evaluate`)

Implemented in `FlagEvaluationService` (distinct from the legacy dashboard counter preview `POST /api/projects/{projectId}/flags/{key}/evaluate`):

1. Resolve `projectId` and `environment` strictly from the validated `X-API-KEY` (client-supplied environment fields are ignored).
2. Load `EnvironmentConfig` from Redis (`FLAG-CFG:<projectId>:<environment>:<flagKey>`, TTL 300s) → MongoDB fallback.
3. Missing flag or environment config → `enabled: false, value: false, reason: "FLAG_NOT_FOUND"`.
4. `enabled == false` → `enabled: false, value: false, reason: "FLAG_DISABLED"`.
5. `targetedUserIds` match OR attribute `rules` match (`ALL` = AND, `ANY` = OR; operators `EQUALS`, `NOT_EQUALS`, `IN`, `NOT_IN`, `EXISTS`, `NOT_EXISTS`) → `reason: "TARGETING_MATCH"`.
6. `rolloutPercentage` (0–100) configured → deterministic `SHA-256(projectId + ":" + environment + ":" + flagKey + ":" + userId)` bucket in `[0, 99]` < `rolloutPercentage` → `reason: "PERCENTAGE_ROLLOUT"`.
7. Otherwise → `defaultValue` (or `true`) → `reason: "DEFAULT"`.

---

## 5. SDK Rate Limiting

- **Default**: `120` requests per `60` seconds per `(projectId, apiKeyId)` (`SDK_RATE_LIMIT_PER_MINUTE`, `SDK_RATE_LIMIT_WINDOW_SECONDS`).
- **Headers**: `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, plus `Retry-After` on `429 Too Many Requests`.
- **Implementation**: Atomic Redis Lua script (`INCR` + `EXPIRE`), fixed-window (may allow brief boundary bursts across adjacent windows), **fail-open** if Redis is unavailable.
- *(Note: Live Redis rate-limit behavior has not yet been verified against a running Redis instance on this host.)*

---

## 6. SDK Usage Examples

Store your API key in an environment variable (`FLAGFLOW_API_KEY`) — never hardcode secrets in source code.

### Java 17 (`java.net.http.HttpClient`)
```java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class FlagFlowExample {
    private static final String BASE_URL = "http://localhost:8080";
    private static final String API_KEY = System.getenv("FLAGFLOW_API_KEY");

    public static void main(String[] args) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();

        // 1. Evaluate a feature flag
        String evalBody = """
                {
                  "userId": "user-123",
                  "attributes": { "country": "IN", "plan": "premium" }
                }
                """;
        HttpRequest evalReq = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + "/api/client/flags/new_dashboard/evaluate"))
                .timeout(Duration.ofSeconds(3))
                .header("X-API-KEY", API_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(evalBody))
                .build();

        HttpResponse<String> evalRes = client.send(evalReq, HttpResponse.BodyHandlers.ofString());
        if (evalRes.statusCode() == 429) {
            System.err.println("Rate limited; retry after: " + evalRes.headers().firstValue("Retry-After").orElse("60") + "s");
        } else if (evalRes.statusCode() == 200) {
            System.out.println("Evaluation: " + evalRes.body());
        } else {
            System.err.println("Fallback to default (HTTP " + evalRes.statusCode() + ")");
        }

        // 2. Fetch a scoped remote configuration
        HttpRequest cfgReq = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + "/api/client/configs/max_retries"))
                .timeout(Duration.ofSeconds(3))
                .header("X-API-KEY", API_KEY)
                .GET()
                .build();
        HttpResponse<String> cfgRes = client.send(cfgReq, HttpResponse.BodyHandlers.ofString());
        System.out.println("Remote Config (" + cfgRes.statusCode() + "): " + cfgRes.body());
    }
}
```

### JavaScript (`fetch` with `AbortController` Timeout)
```javascript
const BASE_URL = "http://localhost:8080";
const API_KEY = process.env.FLAGFLOW_API_KEY; // Never hardcode secrets

async function evaluateFlag(flagKey, userId, attributes = {}, timeoutMs = 3000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(`${BASE_URL}/api/client/flags/${encodeURIComponent(flagKey)}/evaluate`, {
      method: "POST",
      headers: {
        "X-API-KEY": API_KEY,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ userId, attributes }),
      signal: controller.signal,
    });
    if (res.status === 429) {
      const retryAfter = res.headers.get("Retry-After");
      throw new Error(`Rate limit exceeded. Retry after ${retryAfter}s`);
    }
    if (!res.ok) {
      return { flagKey, enabled: false, value: false, reason: "FALLBACK" };
    }
    return await res.json();
  } catch (err) {
    return { flagKey, enabled: false, value: false, reason: "FALLBACK" };
  } finally {
    clearTimeout(timer);
  }
}

async function getRemoteConfig(configKey, timeoutMs = 3000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(`${BASE_URL}/api/client/configs/${encodeURIComponent(configKey)}`, {
      headers: { "X-API-KEY": API_KEY },
      signal: controller.signal,
    });
    if (!res.ok) return null;
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}
```
