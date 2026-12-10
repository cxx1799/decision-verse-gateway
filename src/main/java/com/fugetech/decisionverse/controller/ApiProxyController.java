package com.fugetech.decisionverse.controller;

import com.fugetech.decisionverse.route.ApiProvider;
import com.fugetech.decisionverse.route.ApiRouteResolver;
import com.fugetech.decisionverse.service.JustOneApiProxyService;
import com.fugetech.decisionverse.service.TikHubProxyService;
import com.fugetech.decisionverse.util.RequestPathUtil;
import com.fugetech.decisionverse.util.TikHubResponseUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 统一 API 代理入口：根据请求头来源（{@code X-Source}）与 path channel 路由到
 * TikHub 或 JustOneAPI。
 * <p>
 * - TikHub 路径风格：{@code /api/v1/**}，鉴权 {@code Authorization: Bearer ...}<br>
 * - JustOneAPI 路径风格：{@code /api/**}，鉴权 {@code ?token=}
 */
@Slf4j
@Tag(name = "API Proxy", description = "TikHub / JustOneAPI 统一代理（按 X-Source + channel 路由）")
@RestController
@RequiredArgsConstructor
public class ApiProxyController {

    private final ApiRouteResolver apiRouteResolver;
    private final TikHubProxyService tikHubProxyService;
    private final JustOneApiProxyService justOneApiProxyService;

    @Operation(summary = "统一 API 代理",
            description = "请求头 X-Source=tikhub|justoneapi；未传则按 channel 映射 / 默认提供方路由")
    @RequestMapping(
            value = "/api/**",
            method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT,
                    RequestMethod.DELETE, RequestMethod.PATCH, RequestMethod.HEAD, RequestMethod.OPTIONS}
    )
    public void proxy(HttpServletRequest request,
                      HttpServletResponse response,
                      @RequestBody(required = false) byte[] body) throws IOException {
        String path = request.getRequestURI();
        ApiProvider provider = apiRouteResolver.resolve(request);
        String channel = RequestPathUtil.extractChannel(path);
        log.info("API proxy route provider={}, channel={}, path={}", provider, channel, path);

        try {
            ResponseEntity<byte[]> result;
            if (provider == ApiProvider.JUSTONEAPI) {
                result = justOneApiProxyService.forward(request, body);
            } else {
                result = tikHubProxyService.forward(request, body);
            }
            write(request, response, result);
        } catch (RestClientException ex) {
            log.error("{} upstream error: {}", provider, ex.getMessage());
            write(request, response, TikHubResponseUtil.jsonError(request, HttpStatus.BAD_GATEWAY,
                    "Failed to reach " + provider + " upstream: " + ex.getMessage(),
                    "无法连接上游 " + provider + "：" + ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            write(request, response, TikHubResponseUtil.jsonError(request, HttpStatus.BAD_REQUEST,
                    ex.getMessage(), ex.getMessage()));
        }
    }

    private void write(HttpServletRequest request,
                       HttpServletResponse response,
                       ResponseEntity<byte[]> entity) throws IOException {
        response.setStatus(entity.getStatusCodeValue());

        HttpHeaders headers = entity.getHeaders();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            String name = entry.getKey();
            if (name == null
                    || HttpHeaders.TRANSFER_ENCODING.equalsIgnoreCase(name)
                    || HttpHeaders.CONTENT_LENGTH.equalsIgnoreCase(name)) {
                continue;
            }
            for (String value : entry.getValue()) {
                response.addHeader(name, value);
            }
        }

        if (response.getContentType() == null) {
            response.setContentType(new MediaType("application", "json", StandardCharsets.UTF_8).toString());
        }

        byte[] body = entity.getBody();
        if (body == null || body.length == 0) {
            return;
        }
        if ("HEAD".equalsIgnoreCase(request.getMethod())) {
            response.setContentLength(body.length);
            return;
        }
        response.setContentLength(body.length);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getOutputStream().write(body);
        response.getOutputStream().flush();
    }
}
