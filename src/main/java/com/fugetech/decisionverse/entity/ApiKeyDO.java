package com.fugetech.decisionverse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

@Data
@TableName("api_keys")
public class ApiKeyDO {

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    @TableField("account_id")
    private Integer accountId;

    private String name;

    @TableField("key_hash")
    private String keyHash;

    @TableField("key_prefix")
    private String keyPrefix;

    /** JSON 字符串，权限范围 */
    private String scopes;

    @TableField("created_at")
    private Date createdAt;

    @TableField("expires_at")
    private Date expiresAt;

    @TableField("revoked_at")
    private Date revokedAt;

    @TableField("last_used_at")
    private Date lastUsedAt;
}
