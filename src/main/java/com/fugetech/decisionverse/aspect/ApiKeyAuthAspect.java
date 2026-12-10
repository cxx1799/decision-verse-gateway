package com.fugetech.decisionverse.aspect;

import com.fugetech.decisionverse.config.JustOneApiProperties;
import com.fugetech.decisionverse.config.TikHubProperties;
import com.fugetech.decisionverse.entity.ApiKeyDO;
import com.fugetech.decisionverse.service.ApiKeyCallService;
import com.fugetech.decisionverse.service.ApiKeyService;
import com.fugetech.decisionverse.service.JustOneApiProxyService;
import com.fugetech.decisionverse.util.ApiKeyHashUtil;
import com.fugetech.decisionverse.util.TikHubResponseUtil;
import com.fugetech.decisionverse.web.AuthorizationOverrideRequest;
import com.fugetech.decisionverse.web.TokenQueryOverrideRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.util.Date;

/**
 * 平台 API Key 换票切面：
 * <ul>
 *   <li>TikHub：替换 Authorization 为真实 Bearer Token</li>
 *   <li>JustOneAPI：注入 query token=真实 Token</li>
 * </ul>
 * 并异步落库 {@code api_key_calls}。
 */
@Slf4j
@Aspect
@Order(0)
@Component
@RequiredArgsConstructor
public class ApiKeyAuthAspect {

    private final ApiKeyService apiKeyService;
    private final ApiKeyCallService apiKeyCallService;
    private final TikHubProperties tikHubProperties;
    private final JustOneApiProperties justOneApiProperties;

    @Pointcut("execution(* com.fugetech.decisionverse.service.TikHubProxyService.forward(..))"
            + " || execution(* com.fugetech.decisionverse.service.JustOneApiProxyService.forward(..))")
    public void apiForward() {
    }

    @Around("apiForward()")
    public Object convertAuthorization(ProceedingJoinPoint joinPoint) throws Throwable {
        Object[] args = joinPoint.getArgs();
        if (args == null || args.length < 1 || !(args[0] instanceof HttpServletRequest)) {
            return joinPoint.proceed();
        }

        HttpServletRequest request = (HttpServletRequest) args[0];
        boolean justOne = joinPoint.getTarget() instanceof JustOneApiProxyService
                || JustOneApiProxyService.class.isAssignableFrom(joinPoint.getSignature().getDeclaringType());

        String rawToken = resolveIncomingToken(request, justOne);
        if (!StringUtils.hasText(rawToken)) {
            return joinPoint.proceed();
        }

        String keyHash = ApiKeyHashUtil.sha256Hex(rawToken);
        ApiKeyDO apiKey = apiKeyService.findByKeyHash(keyHash);

        if (apiKey == null) {
            log.debug("API key hash not found locally, pass-through. prefix={}", abbreviate(rawToken));
            return joinPoint.proceed();
        }

        if (apiKey.getRevokedAt() != null) {
            return rejectAndRecord(apiKey, request, HttpStatus.UNAUTHORIZED,
                    "API token status is invalid or not activated.",
                    "API 令牌状态无效或未激活。",
                    "REVOKED", justOne);
        }

        Date expiresAt = apiKey.getExpiresAt();
        if (expiresAt != null && expiresAt.before(new Date())) {
            return rejectAndRecord(apiKey, request, HttpStatus.UNAUTHORIZED,
                    "API token has expired.",
                    "API 令牌已过期。",
                    "EXPIRED", justOne);
        }

        String upstreamToken = justOne
                ? justOneApiProperties.getApiToken()
                : tikHubProperties.getApiToken();
        if (!StringUtils.hasText(upstreamToken)) {
            String provider = justOne ? "JustOneAPI" : "TikHub";
            return rejectAndRecord(apiKey, request, HttpStatus.INTERNAL_SERVER_ERROR,
                    "Server " + provider + " API token is not configured.",
                    "服务端未配置 " + provider + " API Token。",
                    "UPSTREAM_TOKEN_MISSING", justOne);
        }

        String tool = justOne ? ApiKeyCallService.TOOL_JUSTONEAPI : ApiKeyCallService.TOOL_TIKHUB;
        apiKeyService.touchLastUsedAt(apiKey.getId());
        log.info("Platform API key exchanged, id={}, accountId={}, tool={}",
                apiKey.getId(), apiKey.getAccountId(), tool);

        String callId = apiKeyCallService.start(apiKey, request, tool);
        long startedAt = System.currentTimeMillis();

        HttpServletRequest wrapped;
        if (justOne) {
            wrapped = new TokenQueryOverrideRequest(request, upstreamToken.trim());
        } else {
            String bearer = upstreamToken.trim();
            if (!bearer.regionMatches(true, 0, "Bearer ", 0, 7)) {
                bearer = "Bearer " + bearer;
            }
            wrapped = new AuthorizationOverrideRequest(request, bearer);
        }

        Object[] newArgs = args.clone();
        newArgs[0] = wrapped;

        try {
            Object result = joinPoint.proceed(newArgs);
            completeFromResult(callId, startedAt, result);
            return result;
        } catch (Throwable ex) {
            apiKeyCallService.complete(callId, ApiKeyCallService.STATUS_FAILED,
                    HttpStatus.BAD_GATEWAY.value(), ex.getClass().getSimpleName(), startedAt);
            throw ex;
        }
    }

    private String resolveIncomingToken(HttpServletRequest request, boolean justOne) {
        // 统一先看 Authorization；JustOneAPI 也可从 query token 传入平台 Key
        String authorization = resolveAuthorization(request);
        String fromHeader = ApiKeyHashUtil.extractRawToken(authorization);
        if (StringUtils.hasText(fromHeader)) {
            return fromHeader;
        }
        if (justOne) {
            String queryToken = request.getParameter("token");
            if (StringUtils.hasText(queryToken)) {
                return queryToken.trim();
            }
        }
        return null;
    }

    private ResponseEntity<byte[]> rejectAndRecord(ApiKeyDO apiKey,
                                                   HttpServletRequest request,
                                                   HttpStatus status,
                                                   String messageEn,
                                                   String messageZh,
                                                   String errorCode,
                                                   boolean justOne) {
        String tool = justOne ? ApiKeyCallService.TOOL_JUSTONEAPI : ApiKeyCallService.TOOL_TIKHUB;
        String callId = apiKeyCallService.start(apiKey, request, tool);
        long startedAt = System.currentTimeMillis();
        apiKeyCallService.complete(callId, ApiKeyCallService.STATUS_FAILED,
                status.value(), errorCode, startedAt);
        return TikHubResponseUtil.jsonError(request, status, messageEn, messageZh);
    }

    private void completeFromResult(String callId, long startedAt, Object result) {
        Integer httpStatus = null;
        String status = ApiKeyCallService.STATUS_SUCCESS;
        String errorCode = null;
        String upstreamRequestId = null;
        if (result instanceof ResponseEntity) {
            ResponseEntity<?> entity = (ResponseEntity<?>) result;
            httpStatus = entity.getStatusCodeValue();
            if (httpStatus == null || httpStatus >= 400) {
                status = ApiKeyCallService.STATUS_FAILED;
                errorCode = httpStatus == null ? "UNKNOWN" : "HTTP_" + httpStatus;
            }
            Object body = entity.getBody();
            if (body instanceof byte[]) {
                upstreamRequestId = ApiKeyCallService.extractUpstreamRequestId((byte[]) body);
            }
        }
        apiKeyCallService.complete(callId, upstreamRequestId, status, httpStatus, errorCode, startedAt);
    }

    private String resolveAuthorization(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header)) {
            return header;
        }
        String cookie = request.getHeader(HttpHeaders.COOKIE);
        if (!StringUtils.hasText(cookie)) {
            return null;
        }
        for (String part : cookie.split(";")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "Authorization=", 0, "Authorization=".length())) {
                return trimmed.substring("Authorization=".length()).trim();
            }
        }
        return null;
    }

    private String abbreviate(String token) {
        if (token == null) {
            return "";
        }
        return token.length() <= 8 ? token : token.substring(0, 8) + "...";
    }
}
