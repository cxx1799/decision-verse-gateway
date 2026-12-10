package com.fugetech.decisionverse.util;

import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * API Key 哈希工具。表字段 key_hash 为 64 位，对应 SHA-256 十六进制。
 */
public final class ApiKeyHashUtil {

    private ApiKeyHashUtil() {
    }

    /**
     * 从 Authorization 头或原始串中提取裸 token（去掉 Bearer 前缀）。
     */
    public static String extractRawToken(String authorization) {
        if (!StringUtils.hasText(authorization)) {
            return null;
        }
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        return trimmed;
    }

    public static String sha256Hex(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
