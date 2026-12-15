package com.nitnk.FeFlagAndReConfig.services;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;

/**
 * Redis-backed JWT revocation list and rotating refresh token store.
 * Raw refresh tokens are never persisted — only their SHA-256 hashes are stored in Redis.
 */
@Service
public class TokenRevocationService {

    private static final String REVOKED_JTI_PREFIX = "JWT-REVOKED:";
    private static final String USER_REVOKED_BEFORE_PREFIX = "USER-REVOKED-BEFORE:";
    private static final String REFRESH_TOKEN_PREFIX = "REFRESH-TOKEN:";
    public static final long REFRESH_TOKEN_TTL_SECONDS = 7L * 24L * 3600L; // 7 days
    private static final long USER_REVOCATION_TTL_SECONDS = 24L * 3600L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RedisService redisService;

    public TokenRevocationService(RedisService redisService) {
        this.redisService = redisService;
    }

    public void revokeAccessToken(String jti, long remainingTtlSeconds) {
        if (jti == null || jti.isBlank() || redisService == null) {
            return;
        }
        redisService.set(REVOKED_JTI_PREFIX + jti, "1", Math.max(1L, remainingTtlSeconds));
    }

    public void revokeAllUserTokens(String username) {
        if (username == null || username.isBlank() || redisService == null) {
            return;
        }
        redisService.set(USER_REVOKED_BEFORE_PREFIX + username, System.currentTimeMillis(), USER_REVOCATION_TTL_SECONDS);
    }

    public boolean isTokenRevoked(String jti, String username, Date issuedAt) {
        if (redisService == null) {
            return false;
        }
        if (jti != null && !jti.isBlank()) {
            String revoked = redisService.get(REVOKED_JTI_PREFIX + jti, String.class);
            if (revoked != null) {
                return true;
            }
        }
        if (username != null && !username.isBlank() && issuedAt != null) {
            Long revokedBeforeMs = redisService.get(USER_REVOKED_BEFORE_PREFIX + username, Long.class);
            if (revokedBeforeMs != null && issuedAt.getTime() < revokedBeforeMs) {
                return true;
            }
        }
        return false;
    }

    public String issueRefreshToken(String username) {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (redisService != null) {
            redisService.set(REFRESH_TOKEN_PREFIX + sha256Hex(rawToken), username, REFRESH_TOKEN_TTL_SECONDS);
        }
        return rawToken;
    }

    public RotatedRefreshResult rotateRefreshToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || redisService == null) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }
        String oldKey = REFRESH_TOKEN_PREFIX + sha256Hex(rawToken.trim());
        String username = redisService.get(oldKey, String.class);
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }
        // Single-use rotation: delete old refresh token immediately
        redisService.delete(oldKey);
        String nextRefreshToken = issueRefreshToken(username);
        return new RotatedRefreshResult(username, nextRefreshToken);
    }

    public void revokeRefreshToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || redisService == null) {
            return;
        }
        redisService.delete(REFRESH_TOKEN_PREFIX + sha256Hex(rawToken.trim()));
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record RotatedRefreshResult(String username, String refreshToken) {}
}
