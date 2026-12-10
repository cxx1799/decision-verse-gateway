package com.fugetech.decisionverse.route;

import com.fugetech.decisionverse.config.ApiRouteProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiRouteResolverTest {

    private ApiRouteResolver resolver;

    @BeforeEach
    void setUp() {
        ApiRouteProperties properties = new ApiRouteProperties();
        properties.setSourceHeader("X-Source");
        properties.setDefaultProvider("tikhub");
        Map<String, String> routes = new LinkedHashMap<>();
        routes.put("youtube", "justoneapi");
        routes.put("douyin", "tikhub");
        properties.setChannelRoutes(routes);
        resolver = new ApiRouteResolver(properties);
    }

    @Test
    void shouldPreferHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/douyin/x");
        request.addHeader("X-Source", "justoneapi");
        assertEquals(ApiProvider.JUSTONEAPI, resolver.resolve(request));
    }

    @Test
    void shouldRouteByChannelWhenNoHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/youtube/search/v1");
        assertEquals(ApiProvider.JUSTONEAPI, resolver.resolve(request));
    }

    @Test
    void shouldFallbackDefault() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/unknown/x");
        assertEquals(ApiProvider.TIKHUB, resolver.resolve(request));
    }
}
