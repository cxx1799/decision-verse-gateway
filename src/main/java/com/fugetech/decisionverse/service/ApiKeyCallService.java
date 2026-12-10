package com.fugetech.decisionverse.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.fugetech.decisionverse.entity.ApiKeyCallDO;
import com.fugetech.decisionverse.entity.ApiKeyDO;
import com.fugetech.decisionverse.mapper.ApiKeyCallMapper;
import com.fugetech.decisionverse.util.RequestPathUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * api_key_calls 读写：主链路只同步生成 requestId / 采集请求快照，落库走 IO 线程池异步执行。
 */
@Slf4j
@Service
public class ApiKeyCallService {

    public static final String TOOL_TIKHUB = "tikhub";
    public static final String TOOL_JUSTONEAPI = "justoneapi";
    public static final String STATUS_STARTED = "started";
    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_FAILED = "failed";

    private static final int COMPLETE_RETRY = 5;

    private final ApiKeyCallMapper apiKeyCallMapper;
    private final ThreadPoolTaskExecutor ioBoundThreadPool;
    /** 异步 start 尚未落库时，complete 可据此兜底插入 */
    private final ConcurrentHashMap<String, ApiKeyCallDO> pendingStarts = new ConcurrentHashMap<>();

    public ApiKeyCallService(ApiKeyCallMapper apiKeyCallMapper,
                             @Qualifier("ioBoundThreadPool") ThreadPoolTaskExecutor ioBoundThreadPool) {
        this.apiKeyCallMapper = apiKeyCallMapper;
        this.ioBoundThreadPool = ioBoundThreadPool;
    }

    /**
     * 同步返回 request_id，异步插入 started 记录；跳过 / 失败时返回 null。
     *
     * @param tool 上游工具名：{@link #TOOL_TIKHUB} / {@link #TOOL_JUSTONEAPI}
     */
    public String start(ApiKeyDO apiKey, HttpServletRequest request, String tool) {
        if (apiKey == null || apiKey.getId() == null || apiKey.getAccountId() == null) {
            return null;
        }
        String path = resolvePath(request);
        String channel = RequestPathUtil.extractChannel(path);
        if ("tikhub".equalsIgnoreCase(channel)) {
            log.debug("Skip api_key_calls for channel=tikhub, path={}", path);
            return null;
        }

        String requestId = UUID.randomUUID().toString();
        ApiKeyCallDO row = new ApiKeyCallDO();
        row.setRequestId(requestId);
        row.setAccountId(apiKey.getAccountId());
        row.setKeyId(apiKey.getId());
        row.setTool(StringUtils.hasText(tool) ? tool : TOOL_TIKHUB);
        row.setStatus(STATUS_STARTED);
        row.setBusinessIds(buildBusinessIds(request));
        row.setCreatedAt(new Date());
        row.setPath(path);
        row.setChannel(channel);

        pendingStarts.put(requestId, cloneRow(row));
        ioBoundThreadPool.execute(() -> insertStarted(row));
        return requestId;
    }

    /**
     * 异步回写完成态；若上游有 request_id 则修正主键。
     */
    public void complete(String localRequestId,
                         String upstreamRequestId,
                         String status,
                         Integer httpStatus,
                         String errorCode,
                         long startedAtMs) {
        if (!StringUtils.hasText(localRequestId)) {
            return;
        }
        String finalRequestId = StringUtils.hasText(upstreamRequestId) ? upstreamRequestId.trim() : localRequestId;
        if (finalRequestId.length() > 36) {
            log.warn("Upstream request_id too long ({}), keep local id={}", finalRequestId.length(), localRequestId);
            finalRequestId = localRequestId;
        }
        int duration = (int) Math.min(Integer.MAX_VALUE, Math.max(0, System.currentTimeMillis() - startedAtMs));
        String err = truncate(errorCode, 100);
        String finalId = finalRequestId;
        ioBoundThreadPool.execute(() -> completeAsync(localRequestId, finalId, status, httpStatus, err, duration));
    }

    public void complete(String requestId, String status, Integer httpStatus, String errorCode, long startedAtMs) {
        complete(requestId, null, status, httpStatus, errorCode, startedAtMs);
    }

    private void insertStarted(ApiKeyCallDO row) {
        try {
            apiKeyCallMapper.insert(row);
        } catch (Exception ex) {
            log.warn("Async insert api_key_calls failed, requestId={}, keyId={}",
                    row.getRequestId(), row.getKeyId(), ex);
        }
    }

    private void completeAsync(String localRequestId,
                               String finalRequestId,
                               String status,
                               Integer httpStatus,
                               String errorCode,
                               int durationMs) {
        Date completedAt = new Date();
        for (int i = 0; i < COMPLETE_RETRY; i++) {
            try {
                int updated = apiKeyCallMapper.complete(localRequestId, finalRequestId, status, httpStatus,
                        errorCode, completedAt, durationMs);
                if (updated > 0) {
                    pendingStarts.remove(localRequestId);
                    return;
                }
            } catch (Exception ex) {
                // 改主键冲突时退回本地 id 再试一次
                if (!finalRequestId.equals(localRequestId)) {
                    try {
                        int updated = apiKeyCallMapper.complete(localRequestId, localRequestId, status, httpStatus,
                                errorCode, completedAt, durationMs);
                        if (updated > 0) {
                            pendingStarts.remove(localRequestId);
                            return;
                        }
                    } catch (Exception ignore) {
                        log.warn("Async complete fallback update failed, localRequestId={}", localRequestId, ignore);
                    }
                } else {
                    log.warn("Async complete update failed, localRequestId={}, try={}", localRequestId, i, ex);
                }
            }
            sleepQuietly(30L * (i + 1));
        }

        // start 异步尚未写入时兜底：直接插入完成态
        ApiKeyCallDO pending = pendingStarts.remove(localRequestId);
        if (pending == null) {
            log.warn("Async complete gave up, no pending snapshot, localRequestId={}", localRequestId);
            return;
        }
        pending.setRequestId(finalRequestId);
        pending.setStatus(status);
        pending.setHttpStatus(httpStatus);
        pending.setErrorCode(errorCode);
        pending.setCompletedAt(completedAt);
        pending.setDurationMs(durationMs);
        try {
            apiKeyCallMapper.insert(pending);
        } catch (Exception ex) {
            // 可能 start 已插入成功，再尝试按本地 id 更新
            try {
                apiKeyCallMapper.complete(localRequestId, finalRequestId, status, httpStatus,
                        errorCode, completedAt, durationMs);
            } catch (Exception ignore) {
                log.warn("Async complete fallback insert/update failed, localRequestId={}, finalRequestId={}",
                        localRequestId, finalRequestId, ignore);
            }
        }
    }

    public static String extractUpstreamRequestId(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JSONObject json = JSON.parseObject(new String(body, StandardCharsets.UTF_8));
            if (json == null) {
                return null;
            }
            String requestId = json.getString("request_id");
            return StringUtils.hasText(requestId) ? requestId.trim() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private String resolvePath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (StringUtils.hasText(contextPath) && path != null && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        if (!StringUtils.hasText(path)) {
            return "/";
        }
        return path.length() <= 512 ? path : path.substring(0, 512);
    }

    private String buildBusinessIds(HttpServletRequest request) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("path", resolvePath(request));
        map.put("method", request.getMethod());
        if (StringUtils.hasText(request.getQueryString())) {
            map.put("query", request.getQueryString());
        }
        Map<String, String[]> params = request.getParameterMap();
        if (params != null && !params.isEmpty()) {
            Map<String, Object> ids = new LinkedHashMap<>();
            for (Map.Entry<String, String[]> e : params.entrySet()) {
                String[] values = e.getValue();
                if (values == null || values.length == 0) {
                    continue;
                }
                ids.put(e.getKey(), values.length == 1 ? values[0] : values);
            }
            map.put("params", ids);
        }
        return JSON.toJSONString(map);
    }

    private ApiKeyCallDO cloneRow(ApiKeyCallDO src) {
        ApiKeyCallDO copy = new ApiKeyCallDO();
        copy.setRequestId(src.getRequestId());
        copy.setAccountId(src.getAccountId());
        copy.setKeyId(src.getKeyId());
        copy.setTool(src.getTool());
        copy.setStatus(src.getStatus());
        copy.setBusinessIds(src.getBusinessIds());
        copy.setCreatedAt(src.getCreatedAt());
        copy.setPath(src.getPath());
        copy.setChannel(src.getChannel());
        return copy;
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
