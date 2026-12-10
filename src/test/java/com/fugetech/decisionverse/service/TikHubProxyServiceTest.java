package com.fugetech.decisionverse.service;

import com.fugetech.decisionverse.config.TikHubProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TikHubProxyServiceTest {

    private RestTemplate restTemplate;
    private TikHubProxyService service;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        TikHubProperties properties = new TikHubProperties();
        properties.setBaseUrl("https://api.tikhub.io");
        properties.setApiToken("server-token");
        service = new TikHubProxyService(restTemplate, properties);
    }

    @Test
    void shouldForwardPathQueryAndBody() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/tikhub/user/get_user_info");
        request.setQueryString("foo=1");
        request.addHeader("Authorization", "Bearer client-token");

        byte[] upstreamBody = "{\"code\":200}".getBytes(StandardCharsets.UTF_8);
        when(restTemplate.exchange(eq(URI.create("https://api.tikhub.io/api/v1/tikhub/user/get_user_info?foo=1")),
                eq(HttpMethod.GET), any(), eq(byte[].class)))
                .thenReturn(new ResponseEntity<>(upstreamBody, HttpStatus.OK));

        ResponseEntity<byte[]> response = service.forward(request, null);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertArrayEquals(upstreamBody, response.getBody());
    }

    @Test
    void shouldInjectServerTokenWhenClientMissingAuth() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/tikhub/user/get_tiered_discount_info");

        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(), eq(byte[].class)))
                .thenAnswer(invocation -> {
                    org.springframework.http.HttpEntity<?> entity = invocation.getArgument(2);
                    assertEquals("Bearer server-token",
                            entity.getHeaders().getFirst("Authorization"));
                    assertEquals("identity",
                            entity.getHeaders().getFirst("Accept-Encoding"));
                    return new ResponseEntity<>("{}".getBytes(StandardCharsets.UTF_8), HttpStatus.OK);
                });

        ResponseEntity<byte[]> response = service.forward(request, null);
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void shouldDecompressGzipBodyAndSetUtf8ContentType() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/demo");
        request.addHeader("Authorization", "Bearer t");

        byte[] plain = "{\"message_zh\":\"你好\"}".getBytes(StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(baos)) {
            gzip.write(plain);
        }
        org.springframework.http.HttpHeaders upstreamHeaders = new org.springframework.http.HttpHeaders();
        upstreamHeaders.set("Content-Encoding", "gzip");
        upstreamHeaders.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);

        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(), eq(byte[].class)))
                .thenReturn(new ResponseEntity<>(baos.toByteArray(), upstreamHeaders, HttpStatus.OK));

        ResponseEntity<byte[]> response = service.forward(request, null);
        assertArrayEquals(plain, response.getBody());
        assertEquals(StandardCharsets.UTF_8, response.getHeaders().getContentType().getCharset());
        org.junit.jupiter.api.Assertions.assertNull(response.getHeaders().getFirst("Content-Encoding"));
    }
}
