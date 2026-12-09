package com.somtop.modules.payment.domain;

import java.time.LocalDateTime;

public class PaymentView {
    public Long id;
    public String bizType;
    public String bizId;
    public String sid;
    public String playerName;
    public String method;
    public Long amountCent;
    public Integer status;
    public String remark;
    public LocalDateTime paidAt;
}
