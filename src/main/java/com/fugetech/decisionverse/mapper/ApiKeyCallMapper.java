package com.fugetech.decisionverse.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fugetech.decisionverse.entity.ApiKeyCallDO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.stereotype.Repository;

import java.util.Date;

@Repository
public interface ApiKeyCallMapper extends BaseMapper<ApiKeyCallDO> {

    /**
     * 结束调用记录；若 finalRequestId 与 localRequestId 不同，则把主键修正为上游 request_id。
     */
    @Update("<script>"
            + "UPDATE api_key_calls SET "
            + "  request_id = #{finalRequestId}, "
            + "  status = #{status}, "
            + "  http_status = #{httpStatus}, "
            + "  error_code = #{errorCode}, "
            + "  completed_at = #{completedAt}, "
            + "  duration_ms = #{durationMs} "
            + "WHERE request_id = #{localRequestId}"
            + "</script>")
    int complete(@Param("localRequestId") String localRequestId,
                 @Param("finalRequestId") String finalRequestId,
                 @Param("status") String status,
                 @Param("httpStatus") Integer httpStatus,
                 @Param("errorCode") String errorCode,
                 @Param("completedAt") Date completedAt,
                 @Param("durationMs") Integer durationMs);
}
