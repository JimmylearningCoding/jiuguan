package com.somtop.modules.payment.gateway;

import java.time.LocalDateTime;

public record PaymentInitResult(String providerTradeNo, String channel, String payUrl, LocalDateTime expiresAt) {}
