package com.somtop.modules.payment.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pm_payment")
public class PaymentEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public String bizType;
    public String bizId;
    public String method;
    public Long amountCent;
    public Integer status;
    public Long operatorId;
    public LocalDateTime paidAt;
    public String remark;
    public String idempotencyKey;
    public LocalDateTime createdAt;
}
