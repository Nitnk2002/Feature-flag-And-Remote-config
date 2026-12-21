# Production Configuration & Secrets Management Guide

## 1. Profiles
- **`dev` (default)**: Local MongoDB (`localhost:27017`) and Redis (`localhost:6379`), Swagger UI enabled, `DEBUG` logging for application package, localhost CORS defaults.
- **`prod`** (`SPRING_PROFILES_ACTIVE=prod`):
  - Requires external `JWT_SECRET`, `MONGODB_URI`, `REDIS_URI`, and `CORS_ALLOWED_ORIGINS` (startup fails fast via `ProductionConfigValidator` if any are missing or invalid).
  - Swagger UI & OpenAPI JSON are **disabled by default** (`SWAGGER_ENABLED=false`).
  - Stack traces and internal error details are disabled in HTTP responses.
  - Logging defaults to `root: WARN`, `com.nitnk.FeFlagAndReConfig: INFO`.

## 2. Environment Variables
See [.env.example](../.env.example) for the full template. Never commit `.env` files.

| Variable | Required in `prod` | Description |
| :--- | :---: | :--- |
| `SPRING_PROFILES_ACTIVE` | Yes (`prod`) | Active Spring profile (`dev` or `prod`). |
| `JWT_SECRET` | Yes | HS256 signing key, minimum 32 bytes, high entropy. |
| `JWT_EXPIRATION_MS` | No (default `86400000`) | JWT lifetime in ms (24 hours default). |
| `MONGODB_URI` | Yes | MongoDB connection URI. |
| `REDIS_URI` | Yes | Redis connection URI (`redis://` or `rediss://`). |
| `CORS_ALLOWED_ORIGINS` | Yes | Comma-separated allowed origins (`*` is forbidden). |
| `SWAGGER_ENABLED` | No (default `false` in prod) | Set `true` only if Swagger UI should be exposed. |
| `SDK_RATE_LIMIT_PER_MINUTE` | No (default `120`) | Max SDK requests per `(projectId, apiKeyId)` per window. |
| `SDK_RATE_LIMIT_WINDOW_SECONDS` | No (default `60`) | Fixed-window length in seconds. |
| `RESEND_API_KEY` | No (recommended) | Resend API key (`re_...`) for password-reset and team-invite emails. |
| `RESEND_FROM_EMAIL` | No (default `FlagFlow <onboarding@resend.dev>`) | Verified sender identity in Resend. |
| `APP_FRONTEND_URL` | No (default `http://localhost:3000`) | Public frontend URL used in email action links. |

## 3. Health & Readiness Probes (Spring Boot Actuator)
Only the `health` endpoint is exposed, with `show-details: never` so internal hostnames/versions are never leaked:
- `GET /actuator/health` — aggregate status (`UP` / `DOWN`)
- `GET /actuator/health/liveness` — application liveness probe
- `GET /actuator/health/readiness` — dependency readiness probe (MongoDB + Redis)
- All other `/actuator/**` endpoints are explicitly denied (`403`).

## 4. Security Headers & Logging Hygiene
- Every HTTP response includes `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and `Referrer-Policy: no-referrer`.
- Logs never print passwords, JWT tokens, raw API keys, API key hashes (`RedisService.redactKey`), or user evaluation attributes.
- *(Note: Live MongoDB and Redis connectivity and Actuator readiness probes have not yet been verified against live services on this host.)*
