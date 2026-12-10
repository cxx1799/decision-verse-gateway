package com.fugetech.decisionverse.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonResultTest {

    @Test
    void successShouldCarryData() {
        JsonResult<String> result = JsonResult.success("ok");
        assertTrue(result.isSuccess());
        assertEquals(200, result.getCode());
        assertEquals("ok", result.getData());
    }

    @Test
    void errorShouldMarkFail() {
        JsonResult<Void> result = JsonResult.error(400, "bad");
        assertFalse(result.isSuccess());
        assertTrue(result.isFail());
        assertEquals(400, result.getCode());
        assertEquals("bad", result.getMsg());
    }
}
