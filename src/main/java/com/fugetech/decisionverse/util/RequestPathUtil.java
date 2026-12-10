package com.fugetech.decisionverse.util;

import org.springframework.util.StringUtils;

/**
 * 从请求路径解析 channel。
 * <ul>
 *   <li>TikHub：{@code /api/v1/{channel}/...} → channel</li>
 *   <li>JustOneAPI：{@code /api/{channel}/...} → channel（非 v1 段）</li>
 * </ul>
 */
public final class RequestPathUtil {

    private RequestPathUtil() {
    }

    public static String extractChannel(String requestUri) {
        if (!StringUtils.hasText(requestUri)) {
            return null;
        }
        // TikHub: /api/v1/{channel}/...
        int v1Idx = requestUri.indexOf("/v1/");
        if (v1Idx >= 0) {
            return firstSegment(requestUri.substring(v1Idx + 4));
        }
        // JustOneAPI: /api/{channel}/...
        int apiIdx = requestUri.indexOf("/api/");
        if (apiIdx >= 0) {
            return firstSegment(requestUri.substring(apiIdx + 5));
        }
        return null;
    }

    private static String firstSegment(String rest) {
        if (!StringUtils.hasText(rest)) {
            return null;
        }
        int slash = rest.indexOf('/');
        String channel = slash < 0 ? rest : rest.substring(0, slash);
        if (!StringUtils.hasText(channel) || "health".equalsIgnoreCase(channel)) {
            return null;
        }
        return channel;
    }
}
