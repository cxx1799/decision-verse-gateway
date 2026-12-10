package com.fugetech.decisionverse.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fugetech.decisionverse.entity.ApiKeyDO;
import com.fugetech.decisionverse.mapper.ApiKeyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApiKeyService {

    private final ApiKeyMapper apiKeyMapper;

    public ApiKeyDO findByKeyHash(String keyHash) {
        if (!StringUtils.hasText(keyHash)) {
            return null;
        }
        return apiKeyMapper.selectOne(new LambdaQueryWrapper<ApiKeyDO>()
                .eq(ApiKeyDO::getKeyHash, keyHash)
                .last("LIMIT 1"));
    }

    public void touchLastUsedAt(Integer id) {
        if (id == null) {
            return;
        }
        try {
            apiKeyMapper.touchLastUsedAt(id);
        } catch (Exception ex) {
            log.warn("Failed to update api_keys.last_used_at, id={}", id, ex);
        }
    }
}
