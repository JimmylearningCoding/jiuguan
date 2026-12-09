package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_wallet_log")
public class WalletLogEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public String bizType;
    public String bizId;
    public Integer direction;
    public Long amountCent;
    public Long principalAfter;
    public Long bonusAfter;
    public Long operatorId;
    public String remark;
    public String idempotencyKey;
    public LocalDateTime createdAt;
}
