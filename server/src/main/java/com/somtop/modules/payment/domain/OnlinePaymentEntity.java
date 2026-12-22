package com.somtop.modules.payment.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pm_online_payment")
public class OnlinePaymentEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Long customerId;
    public Long orderId;
    public String bizType;
    public String bizId;
    public String outTradeNo;
    public String provider;
    public String channel;
    public Long amountCent;
    public String status;
    public String providerTradeNo;
    public String payUrl;
    public LocalDateTime expiresAt;
    public LocalDateTime paidAt;
    public String fulfillStatus;
    public LocalDateTime fulfilledAt;
    public String fulfillError;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public LocalDateTime deletedAt;
    public Integer version;
}
