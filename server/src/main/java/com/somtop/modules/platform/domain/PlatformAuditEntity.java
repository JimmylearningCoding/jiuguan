package com.somtop.modules.platform.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pf_audit")
public class PlatformAuditEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long operatorId;
    public String action;
    public String targetType;
    public Long targetId;
    public String payloadJson;
    public String ip;
    public String result;
    public LocalDateTime createdAt;
}
