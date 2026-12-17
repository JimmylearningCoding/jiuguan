package com.somtop.modules.order.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("od_order")
public class OrderEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Integer status;
    public Long totalCent;
    public Long drinkCardItemId;
    public Long drinkCardUnits;
    public String deliveryType;
    public String deliveryPosition;
    public Long deliveryBattleId;
    public Long deliveryTableId;
    public String remark;
    public Long operatorId;
    public Long handlerId;
    public LocalDateTime completedAt;
    public String idempotencyKey;
    public LocalDateTime createdAt;
    public Integer version;
}
