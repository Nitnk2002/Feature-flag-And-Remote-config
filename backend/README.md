# FlagFlow — Feature Flag & Remote Config Platform (Backend)

FlagFlow is a multi-tenant backend service built with **Spring Boot**, **MongoDB**, and **Redis** for managing Feature Flags and Remote Configurations across environments, with JWT authentication for dashboard management and SHA-256 hashed, project/environment-scoped API keys for read-only SDK evaluation.

---

## API Documentation (OpenAPI 3 & Swagger UI)

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI 3 JSON**: `http://localhost:8080/v3/api-docs`
- **Full Reference & Java / JavaScript SDK Examples**: [docs/API_DOCUMENTATION.md](docs/API_DOCUMENTATION.md)
- **Production Configuration & Secrets Guide**: [docs/DEPLOYMENT_CONFIG.md](docs/DEPLOYMENT_CONFIG.md) (template: [.env.example](.env.example))

---

## Architecture & Security Highlights

- **Multi-Tenant Isolation**: Organizations → Projects → Feature Flags / Remote Configs / API Keys / Audit Logs, enforced via `AuthorizationService`.
- **Control Plane vs. Data Plane**:
  - **Dashboard APIs (`/api/projects/**`)**: Authenticated via `Authorization: Bearer <JWT>`.
  - **SDK APIs (`/api/client/**`)**: Read-only endpoints authenticated via `X-API-KEY` header (hashed with SHA-256; never stored in plaintext in MongoDB or Redis), strictly scoped to the key's `projectId` and `environment`.
- **Supported Environments**: `development`, `staging`, `production`.

---

## Deterministic Feature Flag Evaluation

### What Evaluation Does
Given a `flagKey`, a `userId`, and optional user `attributes`, the evaluation engine determines whether the feature is enabled for that user in the API key's environment without mutating state.

### Evaluation Precedence
1. **Validate Scope**: Resolve `projectId` and `environment` exclusively from the authenticated `X-API-KEY` (client-supplied environment values are ignored).
2. **Lookup Flag**: Load environment configuration from Redis flag-config cache (`FLAG-CFG:<projectId>:<environment>:<flagKey>`, TTL 5 min) with MongoDB fallback.
3. **Not Found**: If the flag or environment config does not exist → `enabled: false`, `reason: "FLAG_NOT_FOUND"`.
4. **Disabled**: If `enabled == false` in that environment → `enabled: false`, `reason: "FLAG_DISABLED"` (percentage rollout never overrides a disabled flag).
5. **Targeting Rules**: Check explicit `targetedUserIds` and attribute-based rules (`ALL` = AND, `ANY` = OR). If matched → `reason: "TARGETING_MATCH"`.
6. **Deterministic Percentage Rollout**: If `rolloutPercentage` (0–100) is configured, compute `SHA-256(projectId + ":" + environment + ":" + flagKey + ":" + userId)` into a stable bucket `0..99` and enable when `bucket < rolloutPercentage` → `reason: "PERCENTAGE_ROLLOUT"`.
7. **Default Value**: Otherwise return `defaultValue` (or `true` when enabled without rollout/rules) → `reason: "DEFAULT"`.

> **Note on Percentage Rollout**: Rollout assignment is deterministic per `(projectId, environment, flagKey, userId)` — the same user always gets the same result. For small user populations, actual ratios may vary slightly from the target percentage.

### Supported Targeting Operators
- `EQUALS`, `NOT_EQUALS`
- `IN`, `NOT_IN` (list or comma-separated string)
- `EXISTS`, `NOT_EXISTS`

No user-supplied scripts, reflection, or dynamic expressions are executed.

---

## API Usage Examples

### 1. Create a Feature Flag with Targeting & Rollout (Dashboard JWT)
```bash
curl -X POST http://localhost:8080/api/projects/<PROJECT_ID>/flags \
  -H "Authorization: Bearer <JWT_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "key": "new_dashboard",
    "name": "New Dashboard",
    "type": "boolean",
    "environments": [
      {
        "environment": "development",
        "enabled": true,
        "rolloutPercentage": 25,
        "rules": [
          {
            "matchType": "ALL",
            "conditions": [
              { "attribute": "country", "operator": "EQUALS", "value": "IN" },
              { "attribute": "plan", "operator": "EQUALS", "value": "premium" }
            ]
          }
        ]
      },
      {
        "environment": "production",
        "enabled": false,
        "rolloutPercentage": 0
      }
    ]
  }'
```

### 2. Evaluate a Feature Flag (SDK `X-API-KEY`)
```bash
curl -X POST http://localhost:8080/api/client/flags/new_dashboard/evaluate \
  -H "X-API-KEY: <YOUR_SDK_API_KEY>" \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user-123",
    "attributes": {
      "country": "IN",
      "plan": "premium",
      "role": "admin"
    }
  }'
```

**Example Response (`200 OK`):**
```json
{
  "flagKey": "new_dashboard",
  "enabled": true,
  "value": true,
  "reason": "TARGETING_MATCH",
  "environment": "development"
}
```

---

## Redis Caching & Invalidation

- **API Key Cache**: Stored under `API-KEY-HASH:<sha256>` with a minimal non-secret payload (`id`, `projectId`, `environment`, `type`, `revoked`), TTL 1 hour. Evicted immediately on revocation or rotation.
- **Flag Config Cache**: Stored per-environment under `FLAG-CFG:<projectId>:<environment>:<flagKey>`, TTL 5 minutes. Caching the flag config (rather than per-user results) prevents cross-user leakage and avoids storing sensitive user attributes in Redis. Evicted automatically across all environments when a flag is created, updated, or deleted.
- **Resilience**: If Redis is unavailable, `RedisService` logs the error (with secrets redacted) and falls back safely to MongoDB.

---

## Running Locally

### Prerequisites
- JDK 17+
- MongoDB (`localhost:27017`)
- Redis (`localhost:6379`)

### Environment Variables
```powershell
$env:JWT_SECRET="replace-with-a-32-byte-or-longer-random-secret"
$env:MONGODB_URI="mongodb://localhost:27017/feature_flag_remote_config"
$env:REDIS_URI="redis://localhost:6379"
$env:CORS_ALLOWED_ORIGINS="http://localhost:3000,http://localhost:5173"
```

### Run & Test
```powershell
.\mvnw.cmd spring-boot:run

# Run unit & MockMvc security integration tests (no MongoDB/Redis required):
.\mvnw.cmd test "-Dtest=Phase1SecurityTests,Phase2DatabaseTests,Phase3ApiAndLogicTests,Phase5SecurityAndApiIntegrationTests,Phase6ApiKeyHardeningTests,Phase7FeatureFlagEvaluationTests"

# Run live MongoDB + Redis integration tests (requires running local MongoDB & Redis):
$env:RUN_LIVE_INTEGRATION_TESTS="true"
.\mvnw.cmd test "-Dtest=LiveMongoRedisIntegrationTests,FeFlagAndReConfigApplicationTests"
```

---

## Known Limitations
- Live MongoDB index enforcement (`E11000`) and Redis failover must be verified against running MongoDB and Redis instances.
- Dashboard analytics counters (`evaluationsToday`, `connectedSdks`, `teamMembers`) are still placeholder values.
- Rate limiting, config versioning/rollback, and fine-grained RBAC (`OWNER`/`ADMIN`/`EDITOR`/`VIEWER`) are planned for future phases.
