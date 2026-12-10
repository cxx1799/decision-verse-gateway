package com.fugetech.decisionverse.route;

/**
 * 上游 API 提供方。
 */
public enum ApiProvider {
    TIKHUB,
    JUSTONEAPI;

    public static ApiProvider fromHeaderValue(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim().toLowerCase();
        if (v.isEmpty()) {
            return null;
        }
        if ("tikhub".equals(v) || "th".equals(v)) {
            return TIKHUB;
        }
        if ("justoneapi".equals(v) || "justone".equals(v) || "joa".equals(v)) {
            return JUSTONEAPI;
        }
        return null;
    }
}
