package com.fugetech.decisionverse.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

@Data
@TableName("api_key_calls")
public class ApiKeyCallDO {

    @TableId("request_id")
    private String requestId;

    @TableField("account_id")
    private Integer accountId;

    @TableField("key_id")
    private Integer keyId;

    private String tool;

    private String status;

    @TableField("http_status")
    private Integer httpStatus;

    @TableField("error_code")
    private String errorCode;

    /** JSON 字符串 */
    @TableField("business_ids")
    private String businessIds;

    @TableField("created_at")
    private Date createdAt;

    @TableField("completed_at")
    private Date completedAt;

    @TableField("duration_ms")
    private Integer durationMs;

    private String channel;

    /** 请求路径，如 /api/v1/tikhub/user/calculate_price */
    private String path;
}
