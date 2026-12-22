package com.somtop.modules.payment.gateway;

import java.time.LocalDateTime;

public record PaymentQueryResult(boolean paid, String providerTradeNo, String channel,
                                 Long amountCent, LocalDateTime paidAt) {}
