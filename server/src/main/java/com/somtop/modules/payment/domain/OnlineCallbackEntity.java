package com.somtop.modules.payment.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pm_online_callback")
public class OnlineCallbackEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long onlinePaymentId;
    public String provider;
    public String outTradeNo;
    public String providerTradeNo;
    public String dedupeKey;
    public String payloadJson;
    public Integer signatureValid;
    public String processStatus;
    public String errorMessage;
    public LocalDateTime receivedAt;
    public LocalDateTime processedAt;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public LocalDateTime deletedAt;
    public Integer version;
}
