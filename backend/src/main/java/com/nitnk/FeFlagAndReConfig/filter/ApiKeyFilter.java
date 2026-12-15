package com.nitnk.FeFlagAndReConfig.filter;

import com.nitnk.FeFlagAndReConfig.dto.response.CachedApiKey;
import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.repository.ApiKeyRepository;
import com.nitnk.FeFlagAndReConfig.services.ApiKeyService;
import com.nitnk.FeFlagAndReConfig.services.RateLimitService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Collections;

@Component
@Slf4j
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String ATTR_PROJECT_ID = "apiKeyProjectId";
    public static final String ATTR_ENVIRONMENT = "apiKeyEnvironment";
    public static final String ATTR_API_KEY_ID = "apiKeyId";

    private static final int SC_TOO_MANY_REQUESTS = 429;

    private final ApiKeyRepository apiKeyRepository;
    private final RedisService redisService;
    private final RateLimitService rateLimitService;
    private MeterRegistry meterRegistry;

    @Autowired(required = false)
    public void setMeterRegistry(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Autowired
    public ApiKeyFilter(ApiKeyRepository apiKeyRepository, RedisService redisService, RateLimitService rateLimitService) {
        this.apiKeyRepository = apiKeyRepository;
        this.redisService = redisService;
        this.rateLimitService = rateLimitService;
    }

    public ApiKeyFilter(ApiKeyRepository apiKeyRepository, RedisService redisService) {
        this(apiKeyRepository, redisService, null);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        if (request.getMethod().equalsIgnoreCase("OPTIONS")) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!request.getRequestURI().startsWith("/api/client")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Enforce read-only access for SDK API keys (GET, HEAD, and read-only POST /evaluate or /evaluate-all)
        boolean isReadOnlyEvaluate = "POST".equalsIgnoreCase(request.getMethod())
                && (request.getRequestURI().matches("^/api/client/flags/[^/]+/evaluate$")
                || request.getRequestURI().equals("/api/client/flags/evaluate-all"));
        if (!"GET".equalsIgnoreCase(request.getMethod())
                && !"HEAD".equalsIgnoreCase(request.getMethod())
                && !isReadOnlyEvaluate) {
            log.warn("Rejected non-read-only SDK request: {} {}", request.getMethod(), request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\": \"SDK API keys have read-only access\"}");
            return;
        }

        String apiKey = request.getHeader("X-API-KEY");

        if (apiKey == null || apiKey.isBlank()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\": \"Missing X-API-KEY header\"}");
            return;
        }

        String keyHash = ApiKeyGenerator.hashApiKey(apiKey);
        String cacheKey = ApiKeyService.cacheKey(keyHash);

        CachedApiKey cachedKey = redisService.get(cacheKey, CachedApiKey.class);
        if (cachedKey == null) {
            ApiKeyEntity apiKeyEntity = apiKeyRepository.findByKeyHash(keyHash);

            // Safe zero-downtime migration fallback for legacy pre-Phase-6 plaintext keys
            if (apiKeyEntity == null) {
                apiKeyEntity = apiKeyRepository.findByKey(apiKey);
                if (apiKeyEntity != null && !apiKeyEntity.isRevoked()) {
                    apiKeyEntity.setKeyHash(keyHash);
                    apiKeyEntity.setKeyPrefix(ApiKeyGenerator.extractPrefix(apiKey));
                    apiKeyEntity.setKey(null);
                    apiKeyRepository.save(apiKeyEntity);
                    log.info("Migrated legacy API key {} to hashed storage", apiKeyEntity.getId());
                }
            }

            if (apiKeyEntity == null || apiKeyEntity.isRevoked()) {
                log.debug("Rejected invalid or revoked API key for {}", request.getRequestURI());
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"message\": \"Invalid API key\"}");
                return;
            }

            cachedKey = CachedApiKey.fromEntity(apiKeyEntity);
            redisService.set(cacheKey, cachedKey, ApiKeyService.CACHE_TTL_SECONDS);
        }

        if (cachedKey.isRevoked()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\": \"Invalid API key\"}");
            return;
        }

        if (cachedKey.getProjectId() == null || cachedKey.getEnvironment() == null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\": \"API key is not properly scoped to a project and environment\"}");
            return;
        }

        // Enforce per-(projectId, apiKeyId) rate limiting on authenticated SDK requests
        if (rateLimitService != null) {
            RateLimitService.RateLimitResult limitResult =
                    rateLimitService.checkSdkRateLimit(cachedKey.getProjectId(), cachedKey.getId());
            response.setHeader("X-RateLimit-Limit", String.valueOf(limitResult.limit()));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(limitResult.remaining()));
            response.setHeader("X-RateLimit-Reset", String.valueOf(limitResult.resetAtEpochSeconds()));

            if (!limitResult.allowed()) {
                if (meterRegistry != null) {
                    meterRegistry.counter("flagflow.ratelimit.rejected", "scope", "sdk").increment();
                }
                long retryAfter = Math.max(1L, limitResult.resetAtEpochSeconds() - Instant.now().getEpochSecond());
                response.setHeader("Retry-After", String.valueOf(retryAfter));
                response.setStatus(SC_TOO_MANY_REQUESTS);
                response.setContentType("application/json");
                response.getWriter().write("{\"message\": \"Rate limit exceeded. Please retry later.\"}");
                return;
            }
        }

        request.setAttribute(ATTR_PROJECT_ID, cachedKey.getProjectId());
        request.setAttribute(ATTR_ENVIRONMENT, cachedKey.getEnvironment());
        request.setAttribute(ATTR_API_KEY_ID, cachedKey.getId());

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "sdk:" + cachedKey.getId(),
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_SDK_CLIENT"))
        );
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);

        filterChain.doFilter(request, response);
    }
}
