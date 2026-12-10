package com.fugetech.decisionverse.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RequestPathUtilTest {

    @Test
    void shouldExtractTikHubChannel() {
        assertEquals("douyin",
                RequestPathUtil.extractChannel("/api/v1/douyin/xingtu/get_sign_image"));
        assertEquals("tikhub",
                RequestPathUtil.extractChannel("/api/v1/tikhub/user/get_user_info"));
    }

    @Test
    void shouldExtractJustOneApiChannel() {
        assertEquals("youtube",
                RequestPathUtil.extractChannel("/api/youtube/search/v1"));
        assertEquals("xiaohongshu-rednote",
                RequestPathUtil.extractChannel("/api/xiaohongshu-rednote/note-search-v2"));
    }

    @Test
    void shouldReturnNullWhenMissing() {
        assertNull(RequestPathUtil.extractChannel(null));
        assertNull(RequestPathUtil.extractChannel("/health"));
        assertNull(RequestPathUtil.extractChannel("/api/health"));
        assertNull(RequestPathUtil.extractChannel("/api/v1/"));
    }
}
