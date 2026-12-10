package com.fugetech.decisionverse.service;

import com.fugetech.decisionverse.config.TikHubProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import javax.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * 将本地请求原样转发到 TikHub，保证路径、Query、Body、鉴权头与上游一致。
 */
@Slf4j
@Service
public class TikHubProxyService {

    private static final Set<String> REQUEST_SKIP_HEADERS = new HashSet<>(Arrays.asList(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailers", "transfer-encoding", "upgrade", "host", "content-length",
            // 不透传压缩协商，避免上游返回 gzip/br 压缩体被当明文输出成乱码
            "accept-encoding"
    ));

    private static final Set<String> RESPONSE_SKIP_HEADERS = new HashSet<>(Arrays.asList(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailers", "transfer-encoding", "upgrade", "host",
            "content-length", "content-encoding"
    ));

    private final RestTemplate tikHubRestTemplate;
    private final TikHubProperties properties;

    public TikHubProxyService(@Qualifier("tikHubRestTemplate") RestTemplate tikHubRestTemplate,
                              TikHubProperties properties) {
        this.tikHubRestTemplate = tikHubRestTemplate;
        this.properties = properties;
    }

    public ResponseEntity<byte[]> forward(HttpServletRequest request, byte[] body) {
        String targetUrl = buildTargetUrl(request);
        HttpMethod method = HttpMethod.resolve(request.getMethod());
        if (method == null) {
            throw new IllegalArgumentException("Unsupported HTTP method: " + request.getMethod());
        }

        HttpHeaders headers = copyRequestHeaders(request);
        ensureAuthorization(headers, request);
        // 明确要求未压缩响应，保证 JSON 明文 UTF-8
        headers.set(HttpHeaders.ACCEPT_ENCODING, "identity");

        HttpEntity<byte[]> entity = new HttpEntity<>(body, headers);
        log.info("TikHub proxy {} {}", method, targetUrl);

        try {
            ResponseEntity<byte[]> upstream = tikHubRestTemplate.exchange(
                    URI.create(targetUrl), method, entity, byte[].class);

            byte[] responseBody = decompressIfNeeded(upstream.getHeaders(), upstream.getBody());
            HttpHeaders responseHeaders = filterResponseHeaders(upstream.getHeaders());
            ensureUtf8JsonContentType(responseHeaders);

            return ResponseEntity.status(upstream.getStatusCode())
                    .headers(responseHeaders)
                    .body(responseBody);
        } catch (RestClientException ex) {
            log.error("TikHub proxy failed: {} {}", method, targetUrl, ex);
            throw ex;
        }
    }

    private String buildTargetUrl(HttpServletRequest request) {
        String base = trimTrailingSlash(properties.getBaseUrl());
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (StringUtils.hasText(contextPath) && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        String query = request.getQueryString();
        if (StringUtils.hasText(query)) {
            return base + path + "?" + query;
        }
        return base + path;
    }

    private HttpHeaders copyRequestHeaders(HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            if (REQUEST_SKIP_HEADERS.contains(name.toLowerCase())) {
                continue;
            }
            Enumeration<String> values = request.getHeaders(name);
            while (values.hasMoreElements()) {
                headers.add(name, values.nextElement());
            }
        }
        return headers;
    }

    private void ensureAuthorization(HttpHeaders headers, HttpServletRequest request) {
        if (headers.containsKey(HttpHeaders.AUTHORIZATION)) {
            return;
        }
        String cookieAuth = extractAuthorizationFromCookie(request.getHeader(HttpHeaders.COOKIE));
        if (StringUtils.hasText(cookieAuth)) {
            headers.set(HttpHeaders.AUTHORIZATION, cookieAuth);
            return;
        }
        if (StringUtils.hasText(properties.getApiToken())) {
            String token = properties.getApiToken().trim();
            if (!token.regionMatches(true, 0, "Bearer ", 0, 7)) {
                token = "Bearer " + token;
            }
            headers.set(HttpHeaders.AUTHORIZATION, token);
        }
    }

    private String extractAuthorizationFromCookie(String cookieHeader) {
        if (!StringUtils.hasText(cookieHeader)) {
            return null;
        }
        for (String part : cookieHeader.split(";")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "Authorization=", 0, "Authorization=".length())) {
                return trimmed.substring("Authorization=".length()).trim();
            }
        }
        return null;
    }

    private HttpHeaders filterResponseHeaders(HttpHeaders upstream) {
        HttpHeaders headers = new HttpHeaders();
        for (Map.Entry<String, List<String>> entry : upstream.entrySet()) {
            String name = entry.getKey();
            if (name == null || RESPONSE_SKIP_HEADERS.contains(name.toLowerCase())) {
                continue;
            }
            headers.put(name, entry.getValue());
        }
        return headers;
    }

    private void ensureUtf8JsonContentType(HttpHeaders headers) {
        MediaType contentType = headers.getContentType();
        if (contentType == null
                || MediaType.APPLICATION_JSON.includes(contentType)
                || "json".equalsIgnoreCase(contentType.getSubtype())
                || contentType.getSubtype().endsWith("+json")) {
            headers.setContentType(new MediaType("application", "json", StandardCharsets.UTF_8));
        } else if (contentType.getCharset() == null) {
            headers.setContentType(new MediaType(contentType, StandardCharsets.UTF_8));
        }
    }

    /**
     * 若上游仍返回压缩体（部分网关忽略 identity），在此解压后再回传给调用方。
     */
    private byte[] decompressIfNeeded(HttpHeaders headers, byte[] body) {
        if (body == null || body.length == 0) {
            return body;
        }
        String encoding = headers.getFirst(HttpHeaders.CONTENT_ENCODING);
        try {
            if (!StringUtils.hasText(encoding)) {
                // 有些情况下头被中间层吃掉，但 body 仍是 gzip 魔数
                if (isGzip(body)) {
                    return gzipDecompress(body);
                }
                return body;
            }
            String lower = encoding.toLowerCase();
            if (lower.contains("gzip")) {
                return gzipDecompress(body);
            }
            if (lower.contains("deflate")) {
                return deflateDecompress(body);
            }
            if (lower.contains("br")) {
                log.warn("Unsupported Content-Encoding=br, returning raw body; client may see garbled text");
            }
        } catch (IOException ex) {
            log.warn("Failed to decompress upstream body ({}), return raw", encoding, ex);
        }
        return body;
    }

    private boolean isGzip(byte[] body) {
        return body.length >= 2 && (body[0] == (byte) 0x1f) && (body[1] == (byte) 0x8b);
    }

    private byte[] gzipDecompress(byte[] body) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body));
             ByteArrayOutputStream out = new ByteArrayOutputStream(body.length * 2)) {
            copy(in, out);
            return out.toByteArray();
        }
    }

    private byte[] deflateDecompress(byte[] body) throws IOException {
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(body));
             ByteArrayOutputStream out = new ByteArrayOutputStream(body.length * 2)) {
            copy(in, out);
            return out.toByteArray();
        }
    }

    private void copy(java.io.InputStream in, ByteArrayOutputStream out) throws IOException {
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
    }

    private String trimTrailingSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "https://api.tikhub.io";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
