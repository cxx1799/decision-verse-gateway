package com.fugetech.decisionverse.web;

import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletRequestWrapper;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 覆盖 / 注入 query 中的 token（JustOneAPI 鉴权方式）。
 */
public class TokenQueryOverrideRequest extends HttpServletRequestWrapper {

    private final String token;

    public TokenQueryOverrideRequest(HttpServletRequest request, String token) {
        super(request);
        this.token = token;
    }

    @Override
    public String getParameter(String name) {
        if ("token".equalsIgnoreCase(name)) {
            return token;
        }
        return super.getParameter(name);
    }

    @Override
    public String[] getParameterValues(String name) {
        if ("token".equalsIgnoreCase(name)) {
            return new String[]{token};
        }
        return super.getParameterValues(name);
    }

    @Override
    public Map<String, String[]> getParameterMap() {
        Map<String, String[]> map = new LinkedHashMap<>(super.getParameterMap());
        map.put("token", new String[]{token});
        return Collections.unmodifiableMap(map);
    }

    @Override
    public Enumeration<String> getParameterNames() {
        Map<String, String[]> map = getParameterMap();
        return Collections.enumeration(map.keySet());
    }

    @Override
    public String getQueryString() {
        String original = super.getQueryString();
        String encodedToken = urlEncode(token);
        if (!StringUtils.hasText(original)) {
            return "token=" + encodedToken;
        }
        // 去掉已有 token=... 再追加
        StringBuilder sb = new StringBuilder();
        for (String part : original.split("&")) {
            if (!StringUtils.hasText(part)) {
                continue;
            }
            if (part.regionMatches(true, 0, "token=", 0, 6)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(part);
        }
        if (sb.length() > 0) {
            sb.append('&');
        }
        sb.append("token=").append(encodedToken);
        return sb.toString();
    }

    private String urlEncode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }
}
