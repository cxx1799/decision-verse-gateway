package com.fugetech.decisionverse.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "justoneapi")
public class JustOneApiProperties {

    /**
     * JustOneAPI 上游地址。
     */
    private String baseUrl = "https://api.justoneapi.com";

    /**
     * 服务端真实 token；平台 Key 换票后写入 query ?token=
     */
    private String apiToken = "";

    private int connectTimeoutMs = 15_000;

    /**
     * 文档建议 60~120s。
     */
    private int readTimeoutMs = 120_000;
}
