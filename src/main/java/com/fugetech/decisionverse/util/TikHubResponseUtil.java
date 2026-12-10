package com.fugetech.decisionverse.util;

import com.alibaba.fastjson.JSON;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TikHubResponseUtil {

    private TikHubResponseUtil() {
    }

    public static ResponseEntity<byte[]> jsonError(HttpServletRequest request,
                                                   HttpStatus status,
                                                   String messageEn,
                                                   String messageZh) {
        OffsetDateTime now = OffsetDateTime.now(ZoneId.of("America/Los_Angeles"));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", status.value());
        body.put("message", messageEn);
        body.put("message_zh", messageZh);
        body.put("support", "Discord: https://discord.gg/aMEAS8Xsvz");
        body.put("time", now.toString());
        body.put("time_stamp", now.toEpochSecond());
        body.put("time_zone", "America/Los_Angeles");
        body.put("router", request == null ? "" : request.getRequestURI());
        body.put("params", request == null || request.getQueryString() == null ? "" : request.getQueryString());
        body.put("data", null);
        byte[] bytes = JSON.toJSONString(body).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(bytes);
    }
}
