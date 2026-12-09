package com.somtop.modules.payment.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pm_refund")
public class RefundEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long paymentId;
    public Long orderId;
    public Long amountCent;
    public String method;
    public String reason;
    public String idempotencyKey;
    public Integer status;
    public Long operatorId;
    public LocalDateTime refundedAt;
    public LocalDateTime createdAt;
}
