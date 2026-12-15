package com.nitnk.FeFlagAndReConfig.utils;

import com.nitnk.FeFlagAndReConfig.enums.Environment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public class ApiKeyGenerator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int PREFIX_LENGTH = 12;

    public static String generateApiKey() {
        return generateApiKey(null);
    }

    public static String generateApiKey(Environment environment) {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String randomPart = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String envTag = environment == null ? "live" : switch (environment) {
            case PRODUCTION -> "prod";
            case STAGING -> "stg";
            case DEVELOPMENT -> "dev";
        };
        return "ff_" + envTag + "_" + randomPart;
    }

    public static String hashApiKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("API key must not be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public static String extractPrefix(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return "ff_****";
        }
        int len = Math.min(PREFIX_LENGTH, rawKey.length());
        return rawKey.substring(0, len);
    }
}
