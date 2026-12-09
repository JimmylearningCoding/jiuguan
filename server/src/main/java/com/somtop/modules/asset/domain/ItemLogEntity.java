package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_item_log")
public class ItemLogEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Long itemId;
    public Long batchId;
    public Long changeQty;
    public String bizType;
    public String bizId;
    public Long operatorId;
    public String remark;
    public String idempotencyKey;
    public LocalDateTime createdAt;
}
