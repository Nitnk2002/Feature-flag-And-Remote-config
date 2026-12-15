package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.dto.response.CachedApiKey;
import com.nitnk.FeFlagAndReConfig.entity.ApiKeyEntity;
import com.nitnk.FeFlagAndReConfig.enums.Environment;
import com.nitnk.FeFlagAndReConfig.filter.ApiKeyFilter;
import com.nitnk.FeFlagAndReConfig.repository.ApiKeyRepository;
import com.nitnk.FeFlagAndReConfig.services.ApiKeyService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import com.nitnk.FeFlagAndReConfig.utils.ApiKeyGenerator;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class Phase6ApiKeyHardeningTests {

    @Mock private ApiKeyRepository apiKeyRepository;
    @Mock private RedisService redisService;
    @Mock private FilterChain filterChain;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createApiKey_neverStoresRawKeyInMongo_storesSha256HashAndPrefix() {
        ApiKeyService service = new ApiKeyService(apiKeyRepository, redisService);
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(inv -> {
            ApiKeyEntity e = inv.getArgument(0);
            e.setId("key-1");
            return e;
        });

        ApiKeyService.CreatedApiKey created = service.createApiKey(
                "Prod SDK", "proj-1", Environment.PRODUCTION, "client", "alice");

        String rawKey = created.rawKey();
        ApiKeyEntity persisted = created.entity();

        assertTrue(rawKey.startsWith("ff_prod_"));
        assertNull(persisted.getKey(), "Raw API key must NEVER be stored in MongoDB");
        assertEquals(ApiKeyGenerator.hashApiKey(rawKey), persisted.getKeyHash());
        assertEquals(64, persisted.getKeyHash().length(), "SHA-256 hex hash must be 64 characters");
        assertEquals(ApiKeyGenerator.extractPrefix(rawKey), persisted.getKeyPrefix());
        assertFalse(persisted.isRevoked());
    }

    @Test
    void rotateApiKey_evictsOldHash_replacesHashWithoutExposingOldKey() {
        ApiKeyService service = new ApiKeyService(apiKeyRepository, redisService);

        String oldHash = ApiKeyGenerator.hashApiKey("ff_prod_oldSecretKey12345");
        ApiKeyEntity existing = new ApiKeyEntity();
        existing.setId("key-1");
        existing.setProjectId("proj-1");
        existing.setEnvironment(Environment.PRODUCTION);
        existing.setKeyHash(oldHash);
        existing.setKeyPrefix("ff_prod_oldS");
        existing.setRevoked(false);

        when(apiKeyRepository.findById("key-1")).thenReturn(Optional.of(existing));
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiKeyService.CreatedApiKey rotated = service.rotateApiKey("key-1", "proj-1", "alice");

        verify(redisService).delete(ApiKeyService.cacheKey(oldHash));
        assertNotEquals(oldHash, rotated.entity().getKeyHash());
        assertNull(rotated.entity().getKey());
        assertEquals(ApiKeyGenerator.hashApiKey(rotated.rawKey()), rotated.entity().getKeyHash());
        assertTrue(rotated.rawKey().startsWith("ff_prod_"));
    }

    @Test
    void apiKeyFilter_authenticatesHashedKey_cachesNonSecretPayload_andRejectsRevoked() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter(apiKeyRepository, redisService);
        String rawKey = ApiKeyGenerator.generateApiKey(Environment.STAGING);
        String keyHash = ApiKeyGenerator.hashApiKey(rawKey);
        String cacheKey = ApiKeyService.cacheKey(keyHash);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setId("key-stg");
        entity.setProjectId("proj-1");
        entity.setEnvironment(Environment.STAGING);
        entity.setKeyHash(keyHash);
        entity.setRevoked(false);

        when(redisService.get(cacheKey, CachedApiKey.class)).thenReturn(null);
        when(apiKeyRepository.findByKeyHash(keyHash)).thenReturn(entity);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/client/flags");
        req.addHeader("X-API-KEY", rawKey);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertEquals(200, res.getStatus());
        assertEquals("proj-1", req.getAttribute(ApiKeyFilter.ATTR_PROJECT_ID));
        assertEquals(Environment.STAGING, req.getAttribute(ApiKeyFilter.ATTR_ENVIRONMENT));

        ArgumentCaptor<CachedApiKey> cachedCaptor = ArgumentCaptor.forClass(CachedApiKey.class);
        verify(redisService).set(eq(cacheKey), cachedCaptor.capture(), eq(ApiKeyService.CACHE_TTL_SECONDS));
        assertEquals("proj-1", cachedCaptor.getValue().getProjectId());
        assertEquals(Environment.STAGING, cachedCaptor.getValue().getEnvironment());

        // Revoked key in cache must be rejected with 401
        SecurityContextHolder.clearContext();
        CachedApiKey revokedCached = new CachedApiKey("key-stg", "proj-1", Environment.STAGING, "client", true);
        when(redisService.get(cacheKey, CachedApiKey.class)).thenReturn(revokedCached);

        MockHttpServletRequest revokedReq = new MockHttpServletRequest("GET", "/api/client/flags");
        revokedReq.addHeader("X-API-KEY", rawKey);
        MockHttpServletResponse revokedRes = new MockHttpServletResponse();

        filter.doFilter(revokedReq, revokedRes, filterChain);
        assertEquals(401, revokedRes.getStatus());
    }

    @Test
    void apiKeyFilter_lazilyMigratesLegacyPlaintextKeyToHashedStorage() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter(apiKeyRepository, redisService);
        String legacyRawKey = "legacyPlaintextKeyFromBeforePhase6";
        String keyHash = ApiKeyGenerator.hashApiKey(legacyRawKey);
        String cacheKey = ApiKeyService.cacheKey(keyHash);

        ApiKeyEntity legacyEntity = new ApiKeyEntity();
        legacyEntity.setId("legacy-1");
        legacyEntity.setProjectId("proj-legacy");
        legacyEntity.setEnvironment(Environment.DEVELOPMENT);
        legacyEntity.setKey(legacyRawKey);
        legacyEntity.setKeyHash(null);
        legacyEntity.setRevoked(false);

        when(redisService.get(cacheKey, CachedApiKey.class)).thenReturn(null);
        when(apiKeyRepository.findByKeyHash(keyHash)).thenReturn(null);
        when(apiKeyRepository.findByKey(legacyRawKey)).thenReturn(legacyEntity);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/client/configs");
        req.addHeader("X-API-KEY", legacyRawKey);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, filterChain);

        assertEquals(200, res.getStatus());
        assertEquals(keyHash, legacyEntity.getKeyHash());
        assertNotNull(legacyEntity.getKeyPrefix());
        assertNull(legacyEntity.getKey(), "Legacy plaintext key must be cleared once migrated");
        verify(apiKeyRepository).save(legacyEntity);
        verify(filterChain).doFilter(req, res);
    }
}
