package com.fugetech.decisionverse.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ApiKeyCallServiceExtractTest {

    @Test
    void shouldExtractRequestId() {
        byte[] body = ("{\"code\":200,\"request_id\":\"e3c3abd4-701e-4d59-b448-951e783acf27\","
                + "\"message\":\"ok\"}").getBytes(StandardCharsets.UTF_8);
        assertEquals("e3c3abd4-701e-4d59-b448-951e783acf27",
                ApiKeyCallService.extractUpstreamRequestId(body));
    }

    @Test
    void shouldReturnNullWhenMissing() {
        assertNull(ApiKeyCallService.extractUpstreamRequestId(null));
        assertNull(ApiKeyCallService.extractUpstreamRequestId("{}".getBytes(StandardCharsets.UTF_8)));
        assertNull(ApiKeyCallService.extractUpstreamRequestId("not-json".getBytes(StandardCharsets.UTF_8)));
    }
}
