package com.fugetech.decisionverse.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ApiKeyHashUtilTest {

    @Test
    void extractRawTokenShouldStripBearer() {
        assertEquals("abc", ApiKeyHashUtil.extractRawToken("Bearer abc"));
        assertEquals("abc", ApiKeyHashUtil.extractRawToken("bearer abc"));
        assertEquals("abc", ApiKeyHashUtil.extractRawToken("abc"));
        assertNull(ApiKeyHashUtil.extractRawToken(null));
    }

    @Test
    void sha256HexShouldBe64Chars() {
        String hash = ApiKeyHashUtil.sha256Hex("test-key");
        assertEquals(64, hash.length());
        assertEquals("62af8704764faf8ea82fc61ce9c4c3908b6cb97d463a634e9e587d7c885db0ef", hash);
    }
}
