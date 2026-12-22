package com.somtop.modules.payment.gateway;

import java.time.LocalDateTime;

public record PaymentInitCommand(String outTradeNo, Long amountCent, String subject,
                                 Long customerId, String playerSid,
                                 String notifyUrl, String returnUrl, LocalDateTime expiresAt) {}
