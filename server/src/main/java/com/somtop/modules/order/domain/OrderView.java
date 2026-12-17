package com.somtop.modules.order.domain;

import java.time.LocalDateTime;

public class OrderView {
    public Long id;
    public Long playerId;
    public String sid;
    public String playerName;
    public Integer status;
    public Long totalCent;
    public Long drinkCardItemId;
    public Long drinkCardUnits;
    public Long paidCent;
    public Long refundedCent;
    public String deliveryType;
    public String deliveryPosition;
    public Long deliveryBattleId;
    public Long deliveryTableId;
    public String remark;
    public String productSummary;
    public Integer itemCount;
    public LocalDateTime createdAt;
    public LocalDateTime completedAt;
    public Long handlerId;
    public String handlerName;
    public String handlerUsername;
}
