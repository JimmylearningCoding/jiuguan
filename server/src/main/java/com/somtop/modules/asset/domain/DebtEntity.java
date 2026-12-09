package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_debt")
public class DebtEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public String bizType;
    public String bizId;
    public Long amountCent;
    public Long paidCent;
    public Integer status;
    public String remark;
    public LocalDateTime createdAt;
}
