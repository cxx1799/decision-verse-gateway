package com.fugetech.decisionverse.aspect;

import com.fugetech.decisionverse.config.JustOneApiProperties;
import com.fugetech.decisionverse.config.TikHubProperties;
import com.fugetech.decisionverse.entity.ApiKeyDO;
import com.fugetech.decisionverse.service.ApiKeyCallService;
import com.fugetech.decisionverse.service.ApiKeyService;
import com.fugetech.decisionverse.service.TikHubProxyService;
import com.fugetech.decisionverse.util.ApiKeyHashUtil;
import com.fugetech.decisionverse.web.AuthorizationOverrideRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiKeyAuthAspectTest {

    private ApiKeyService apiKeyService;
    private ApiKeyCallService apiKeyCallService;
    private TikHubProperties tikHubProperties;
    private JustOneApiProperties justOneApiProperties;
    private ApiKeyAuthAspect aspect;
    private ProceedingJoinPoint joinPoint;
    private TikHubProxyService tikHubProxyService;

    @BeforeEach
    void setUp() {
        apiKeyService = mock(ApiKeyService.class);
        apiKeyCallService = mock(ApiKeyCallService.class);
        tikHubProperties = new TikHubProperties();
        tikHubProperties.setApiToken("real-tikhub-token");
        justOneApiProperties = new JustOneApiProperties();
        justOneApiProperties.setApiToken("real-justone-token");
        aspect = new ApiKeyAuthAspect(apiKeyService, apiKeyCallService, tikHubProperties, justOneApiProperties);
        joinPoint = mock(ProceedingJoinPoint.class);
        tikHubProxyService = mock(TikHubProxyService.class);
        when(joinPoint.getTarget()).thenReturn(tikHubProxyService);
        Signature signature = mock(Signature.class);
        when(signature.getDeclaringType()).thenReturn((Class) TikHubProxyService.class);
        when(joinPoint.getSignature()).thenReturn(signature);
    }

    @Test
    void shouldPassThroughWhenKeyNotInDb() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer unknown-key");
        Object[] args = new Object[]{request, null};
        when(joinPoint.getArgs()).thenReturn(args);
        when(apiKeyService.findByKeyHash(ApiKeyHashUtil.sha256Hex("unknown-key"))).thenReturn(null);
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = aspect.convertAuthorization(joinPoint);
        assertEquals("ok", result);
        verify(joinPoint).proceed();
        verify(apiKeyCallService, never()).start(any(), any(), anyString());
    }

    @Test
    void shouldExchangeAndRecordWhenKeyValid() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/douyin/xingtu/get_sign_image");
        request.addHeader("Authorization", "Bearer platform-key");
        Object[] args = new Object[]{request, null};
        when(joinPoint.getArgs()).thenReturn(args);

        ApiKeyDO apiKey = new ApiKeyDO();
        apiKey.setId(1);
        apiKey.setAccountId(9);
        apiKey.setKeyPrefix("platfor");
        when(apiKeyService.findByKeyHash(ApiKeyHashUtil.sha256Hex("platform-key"))).thenReturn(apiKey);
        when(apiKeyCallService.start(eq(apiKey), any(), eq(ApiKeyCallService.TOOL_TIKHUB))).thenReturn("req-1");
        byte[] body = ("{\"code\":200,\"request_id\":\"e3c3abd4-701e-4d59-b448-951e783acf27\"}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(joinPoint.proceed(any())).thenAnswer(invocation -> {
            Object[] newArgs = invocation.getArgument(0);
            assertTrue(newArgs[0] instanceof AuthorizationOverrideRequest);
            AuthorizationOverrideRequest wrapped = (AuthorizationOverrideRequest) newArgs[0];
            assertEquals("Bearer real-tikhub-token", wrapped.getHeader("Authorization"));
            return ResponseEntity.ok(body);
        });

        Object result = aspect.convertAuthorization(joinPoint);
        assertEquals(body, ((ResponseEntity<?>) result).getBody());
        verify(apiKeyService).touchLastUsedAt(1);
        verify(apiKeyCallService).start(eq(apiKey), any(), eq(ApiKeyCallService.TOOL_TIKHUB));
        verify(apiKeyCallService).complete(eq("req-1"),
                eq("e3c3abd4-701e-4d59-b448-951e783acf27"),
                eq(ApiKeyCallService.STATUS_SUCCESS),
                eq(200), isNull(), anyLong());
    }

    @Test
    void shouldRejectExpiredKeyAndRecord() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/demo/x");
        request.addHeader("Authorization", "Bearer expired-key");
        when(joinPoint.getArgs()).thenReturn(new Object[]{request, null});

        ApiKeyDO apiKey = new ApiKeyDO();
        apiKey.setId(2);
        apiKey.setAccountId(3);
        apiKey.setExpiresAt(new Date(System.currentTimeMillis() - 60_000));
        when(apiKeyService.findByKeyHash(ApiKeyHashUtil.sha256Hex("expired-key"))).thenReturn(apiKey);
        when(apiKeyCallService.start(eq(apiKey), any(), eq(ApiKeyCallService.TOOL_TIKHUB))).thenReturn("req-2");

        @SuppressWarnings("unchecked")
        ResponseEntity<byte[]> result = (ResponseEntity<byte[]>) aspect.convertAuthorization(joinPoint);
        assertEquals(HttpStatus.UNAUTHORIZED, result.getStatusCode());
        verify(joinPoint, never()).proceed();
        verify(joinPoint, never()).proceed(any());
        verify(apiKeyCallService).complete(eq("req-2"), eq(ApiKeyCallService.STATUS_FAILED),
                eq(401), eq("EXPIRED"), anyLong());
    }

    @Test
    void shouldProceedWhenNoAuthorization() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        when(joinPoint.getArgs()).thenReturn(new Object[]{request, null});
        when(joinPoint.proceed()).thenReturn("ok");

        assertSame("ok", aspect.convertAuthorization(joinPoint));
        verify(apiKeyService, never()).findByKeyHash(anyString());
    }
}
