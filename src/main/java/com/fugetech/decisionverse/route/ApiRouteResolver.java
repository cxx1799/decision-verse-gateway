package com.fugetech.decisionverse.route;

import com.fugetech.decisionverse.config.ApiRouteProperties;
import com.fugetech.decisionverse.util.RequestPathUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 根据请求头来源字段 + path channel 决定上游：TikHub / JustOneAPI。
 * <p>
 * 优先级：请求头 {@code api-route.source-header} &gt; channel 映射 &gt; 默认提供方。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiRouteResolver {

    private final ApiRouteProperties properties;

    public ApiProvider resolve(HttpServletRequest request) {
        String headerName = properties.getSourceHeader();
        String sourceHeader = request.getHeader(headerName);
        if (!StringUtils.hasText(sourceHeader)) {
            // 兼容小写 source
            sourceHeader = request.getHeader("source");
        }
        ApiProvider fromHeader = ApiProvider.fromHeaderValue(sourceHeader);
        if (fromHeader != null) {
            log.debug("API route by header {}: {} -> {}", headerName, sourceHeader, fromHeader);
            return fromHeader;
        }

        String channel = RequestPathUtil.extractChannel(request.getRequestURI());
        if (StringUtils.hasText(channel)) {
            Map<String, String> routes = properties.getChannelRoutes();
            if (routes != null) {
                String mapped = routes.get(channel);
                if (!StringUtils.hasText(mapped)) {
                    mapped = routes.get(channel.toLowerCase());
                }
                ApiProvider fromChannel = ApiProvider.fromHeaderValue(mapped);
                if (fromChannel != null) {
                    log.debug("API route by channel {}: {} -> {}", channel, mapped, fromChannel);
                    return fromChannel;
                }
            }
        }

        ApiProvider fallback = ApiProvider.fromHeaderValue(properties.getDefaultProvider());
        if (fallback == null) {
            fallback = ApiProvider.TIKHUB;
        }
        log.debug("API route fallback -> {}, channel={}", fallback, channel);
        return fallback;
    }
}
