package com.fugetech.decisionverse.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "api-route")
public class ApiRouteProperties {

    /**
     * 来源头字段名，例如 X-Source / source。
     */
    private String sourceHeader = "X-Source";

    /**
     * 未传来源头时的默认上游。
     */
    private String defaultProvider = "tikhub";

    /**
     * channel → 上游提供方（tikhub / justoneapi）。
     * 仅在请求头未指定来源时生效。
     */
    private Map<String, String> channelRoutes = new LinkedHashMap<>();
}
