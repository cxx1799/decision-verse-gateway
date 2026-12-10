package com.fugetech.decisionverse.service;

import com.fugetech.decisionverse.config.JustOneApiProperties;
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
 * 透传到 JustOneAPI：路径/方法/Query/Body 保持一致，鉴权使用 query {@code token}。
 *
 * @see <a href="https://docs.justoneapi.com/zh/usage">JustOneAPI 使用指南</a>
 */
@Slf4j
@Service
public class JustOneApiProxyService {

    private static final Set<String> REQUEST_SKIP_HEADERS = new HashSet<>(Arrays.asList(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailers", "transfer-encoding", "upgrade", "host", "content-length",
            "accept-encoding",
            // JustOneAPI 使用 query token，不转发 Authorization
            "authorization"
    ));

    private static final Set<String> RESPONSE_SKIP_HEADERS = new HashSet<>(Arrays.asList(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailers", "transfer-encoding", "upgrade", "host",
            "content-length", "content-encoding"
    ));

    private final RestTemplate justOneApiRestTemplate;
    private final JustOneApiProperties properties;

    public JustOneApiProxyService(@Qualifier("justOneApiRestTemplate") RestTemplate justOneApiRestTemplate,
                                  JustOneApiProperties properties) {
        this.justOneApiRestTemplate = justOneApiRestTemplate;
        this.properties = properties;
    }

    public ResponseEntity<byte[]> forward(HttpServletRequest request, byte[] body) {
        String targetUrl = buildTargetUrl(request);
        HttpMethod method = HttpMethod.resolve(request.getMethod());
        if (method == null) {
            throw new IllegalArgumentException("Unsupported HTTP method: " + request.getMethod());
        }

        HttpHeaders headers = copyRequestHeaders(request);
        headers.set(HttpHeaders.ACCEPT_ENCODING, "identity");

        HttpEntity<byte[]> entity = new HttpEntity<>(body, headers);
        log.info("JustOneAPI proxy {} {}", method, maskToken(targetUrl));

        try {
            ResponseEntity<byte[]> upstream = justOneApiRestTemplate.exchange(
                    URI.create(targetUrl), method, entity, byte[].class);

            byte[] responseBody = decompressIfNeeded(upstream.getHeaders(), upstream.getBody());
            HttpHeaders responseHeaders = filterResponseHeaders(upstream.getHeaders());
            ensureUtf8JsonContentType(responseHeaders);

            return ResponseEntity.status(upstream.getStatusCode())
                    .headers(responseHeaders)
                    .body(responseBody);
        } catch (RestClientException ex) {
            log.error("JustOneAPI proxy failed: {} {}", method, maskToken(targetUrl), ex);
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
        // 若切面未注入 token，且配置了服务端 token，则补上
        if (!containsToken(query) && StringUtils.hasText(properties.getApiToken())) {
            String tokenParam = "token=" + urlEncode(properties.getApiToken().trim());
            query = StringUtils.hasText(query) ? query + "&" + tokenParam : tokenParam;
        }

        if (StringUtils.hasText(query)) {
            return base + path + "?" + query;
        }
        return base + path;
    }

    private boolean containsToken(String query) {
        if (!StringUtils.hasText(query)) {
            return false;
        }
        for (String part : query.split("&")) {
            if (part.regionMatches(true, 0, "token=", 0, 6)) {
                return true;
            }
        }
        return false;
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

    private byte[] decompressIfNeeded(HttpHeaders headers, byte[] body) {
        if (body == null || body.length == 0) {
            return body;
        }
        String encoding = headers.getFirst(HttpHeaders.CONTENT_ENCODING);
        try {
            if (!StringUtils.hasText(encoding)) {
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
        } catch (IOException ex) {
            log.warn("Failed to decompress JustOneAPI body ({}), return raw", encoding, ex);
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
            return "https://api.justoneapi.com";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String urlEncode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    private String maskToken(String url) {
        if (url == null) {
            return null;
        }
        return url.replaceAll("(?i)([?&]token=)[^&]*", "$1***");
    }
}
