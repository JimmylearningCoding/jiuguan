package com.somtop.modules.payment.api.dto;

import java.util.List;
import java.util.Map;

public final class PaymentDtos {
    private PaymentDtos() {}
    public record Summary(long totalCent, long refundCent, long netCent, List<Map<String, Object>> methods) {}
}
