package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_debt_log")
public class DebtLogEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long debtId;
    public Long playerId;
    public String action;
    public Long changeCent;
    public Long operatorId;
    public String remark;
    public LocalDateTime createdAt;
}
