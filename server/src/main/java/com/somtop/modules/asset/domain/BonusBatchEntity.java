package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_bonus_batch")
public class BonusBatchEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Long amountCent;
    public Long remainingCent;
    public String source;
    public LocalDateTime expireAt;
    public LocalDateTime createdAt;
}
