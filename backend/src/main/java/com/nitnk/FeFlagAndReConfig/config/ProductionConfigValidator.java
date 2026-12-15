package com.nitnk.FeFlagAndReConfig.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Fails fast on startup when the 'prod' profile is active and required secrets
 * or safe CORS origins are missing or misconfigured. Never logs secret values.
 */
@Component
@Slf4j
public class ProductionConfigValidator {

    private final Environment environment;
    private final String jwtSecret;
    private final String mongoUri;
    private final String redisUri;
    private final String corsAllowedOrigins;

    public ProductionConfigValidator(
            Environment environment,
            @Value("${secret.key:}") String jwtSecret,
            @Value("${spring.data.mongodb.uri:}") String mongoUri,
            @Value("${spring.data.redis.url:}") String redisUri,
            @Value("${cors.allowed-origins:}") String corsAllowedOrigins) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.mongoUri = mongoUri;
        this.redisUri = redisUri;
        this.corsAllowedOrigins = corsAllowedOrigins;
    }

    @PostConstruct
    public void validate() {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Production startup blocked: JWT_SECRET must be set and at least 32 bytes long.");
        }
        if (mongoUri == null || mongoUri.isBlank()) {
            throw new IllegalStateException("Production startup blocked: MONGODB_URI must be set.");
        }
        if (redisUri == null || redisUri.isBlank()) {
            throw new IllegalStateException("Production startup blocked: REDIS_URI must be set.");
        }
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            throw new IllegalStateException("Production startup blocked: CORS_ALLOWED_ORIGINS must be explicitly configured.");
        }
        boolean hasWildcard = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .anyMatch("*"::equals);
        if (hasWildcard) {
            throw new IllegalStateException("Production startup blocked: wildcard '*' is forbidden in CORS_ALLOWED_ORIGINS.");
        }
        log.info("Production configuration validated successfully.");
    }
}
