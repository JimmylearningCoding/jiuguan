package com.somtop.modules.order.api.dto;

import com.somtop.modules.order.domain.OrderItemEntity;
import com.somtop.modules.order.domain.OrderView;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.domain.RefundEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class OrderDtos {
    private OrderDtos() {}

    public record ItemInput(@NotNull Long itemId, Long skuId, @NotNull Integer quantity) {}
    public record CreateOrderRequest(String playerSid, @NotEmpty List<ItemInput> items,
                                     String deliveryType, String deliveryPosition, String remark) {}
    public record PayRequest(@NotBlank String method, Long ticketItemId, Integer ticketQty, String remark) {}
    public record ConfirmPackageRequest(@NotBlank String playerSid, @NotNull Long packageId,
                                        @NotBlank String posMethod, @NotNull Boolean posReceived) {}
    public record RefundRequest(Long amountCent, @NotBlank String reason, String method, Long ticketItemId) {}
    public record CancelRequest(String reason) {}

    public record OrderVO(Long id, Long playerId, String sid, String playerName, Integer status,
                          Long totalCent, Long drinkCardItemId, Long drinkCardUnits,
                          Long paidCent, Long refundedCent, String deliveryType,
                          String deliveryPosition, String remark, String productSummary, Integer itemCount,
                          String createdAt, String completedAt,
                          Long handlerId, String handlerName, String handlerUsername) {}
    public record OrderItemVO(Long id, Long itemId, Long skuId, Integer quantity, Long unitPriceCent,
                              Integer refundQty, String snapshotJson) {}
    public record OrderDetailVO(OrderVO order, List<OrderItemVO> items, List<PaymentEntity> payments,
                                List<RefundEntity> refunds) {}
    public record OrderNotificationItemVO(String name, Integer quantity) {}
    public record OrderNotificationVO(Long id, String sid, String playerName, String productSummary,
                                      List<OrderNotificationItemVO> items, String deliveryPosition,
                                      String remark, String createdAt, Long drinkCardUnits) {}
    public record OrderNotificationFeed(boolean baseline, long latestId, List<OrderNotificationVO> orders) {}
    public record PageResponse(List<OrderVO> rows, long total, int page, int pageSize) {}
    public record LedgerResponse(List<?> rows, long total, int page, int pageSize) {}
}
