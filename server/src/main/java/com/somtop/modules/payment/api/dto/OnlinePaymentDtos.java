package com.somtop.modules.payment.api.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public final class OnlinePaymentDtos {
    private OnlinePaymentDtos() {}

    public record CreatePackagePaymentRequest(@NotNull Long packageId) {}
    public record OnlinePaymentAvailability(boolean enabled, String provider, boolean mock) {}
    public record OnlinePaymentSession(Long id, Long orderId, String status, Long amountCent,
                                       String provider, String channel, String payUrl,
                                       LocalDateTime expiresAt, String fulfillStatus) {}
}
