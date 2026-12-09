package com.somtop.modules.audit.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("sys_audit_log")
public class AuditLogEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long userId;
    public String action;
    public String targetType;
    public Long targetId;
    public Integer level;
    public String paramsJson;
    public String ip;
    public Integer durationMs;
    public String result;
    public LocalDateTime createdAt;
}
