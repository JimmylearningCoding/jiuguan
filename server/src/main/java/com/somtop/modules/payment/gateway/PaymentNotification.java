package com.somtop.modules.payment.gateway;

import java.time.LocalDateTime;

public record PaymentNotification(String provider, String outTradeNo, String providerTradeNo,
                                  Long amountCent, boolean paid, String channel,
                                  LocalDateTime paidAt, String dedupeKey, String rawPayload) {}
