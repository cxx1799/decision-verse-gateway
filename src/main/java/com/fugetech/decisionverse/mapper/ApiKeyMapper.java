package com.fugetech.decisionverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fugetech.decisionverse.entity.ApiKeyDO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.stereotype.Repository;

@Repository
public interface ApiKeyMapper extends BaseMapper<ApiKeyDO> {

    @Update("UPDATE api_keys SET last_used_at = NOW() WHERE id = #{id}")
    int touchLastUsedAt(@Param("id") Integer id);
}
