package com.fugetech.decisionverse.web;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletRequestWrapper;
import java.util.Collections;
import java.util.Enumeration;

/**
 * 覆盖 Authorization 头，供代理切面将平台 Key 替换为真实 TikHub Token。
 */
public class AuthorizationOverrideRequest extends HttpServletRequestWrapper {

    private final String authorization;

    public AuthorizationOverrideRequest(HttpServletRequest request, String authorization) {
        super(request);
        this.authorization = authorization;
    }

    @Override
    public String getHeader(String name) {
        if ("Authorization".equalsIgnoreCase(name)) {
            return authorization;
        }
        return super.getHeader(name);
    }

    @Override
    public Enumeration<String> getHeaders(String name) {
        if ("Authorization".equalsIgnoreCase(name)) {
            return Collections.enumeration(Collections.singletonList(authorization));
        }
        return super.getHeaders(name);
    }
}
