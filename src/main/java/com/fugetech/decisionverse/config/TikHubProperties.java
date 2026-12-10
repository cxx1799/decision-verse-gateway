package com.fugetech.decisionverse.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "tikhub")
public class TikHubProperties {

    /**
     * TikHub 上游地址，默认生产环境。
     */
    private String baseUrl = "https://api.tikhub.io";

    /**
     * 可选：服务端默认 API Token。
     * 当调用方未传 Authorization 时注入；调用方已传则优先使用调用方的 Token。
     */
    private String apiToken = "";

    private int connectTimeoutMs = 15_000;

    /**
     * TikHub 文档提示部分请求可能超过 30s，默认放宽到 120s。
     */
    private int readTimeoutMs = 120_000;
}
