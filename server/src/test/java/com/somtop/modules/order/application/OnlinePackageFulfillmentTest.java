package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.item.infrastructure.ComponentMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.SkuMapper;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderItemEntity;
import com.somtop.modules.order.infrastructure.OrderItemMapper;
import com.somtop.modules.order.infrastructure.OrderMapper;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import com.somtop.modules.payment.infrastructure.RefundMapper;
import com.somtop.modules.player.application.CustomerAppService;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OnlinePackageFulfillmentTest {
    private OrderMapper orderMapper;
    private OrderItemMapper itemMapper;
    private PaymentMapper paymentMapper;
    private AssetService assetService;
    private AuditService auditService;
    private OrderService service;
    private OrderEntity order;
    private OrderItemEntity line;

    @BeforeEach void setUp() {
        orderMapper = mock(OrderMapper.class);
        itemMapper = mock(OrderItemMapper.class);
        paymentMapper = mock(PaymentMapper.class);
        assetService = mock(AssetService.class);
        auditService = mock(AuditService.class);
        service = new OrderService(orderMapper, itemMapper, paymentMapper, mock(RefundMapper.class), mock(PlayerMapper.class),
                mock(ItemMapper.class), mock(SkuMapper.class), mock(ComponentMapper.class), assetService, auditService,
                new ObjectMapper(), mock(com.somtop.modules.qr.application.QrCodeService.class),
                mock(CustomerAppService.class), mock(MembershipMapper.class));
        TenantContext.set(new TenantInfo(1L, 11L, 0L, "system", null));

        order = new OrderEntity();
        order.id = 55L; order.tenantId = 1L; order.storeId = 11L; order.playerId = 88L;
        order.status = 0; order.totalCent = 19800L; order.deliveryType = "PACKAGE_ONLINE";
        line = new OrderItemEntity();
        line.tenantId = 1L; line.storeId = 11L; line.orderId = 55L; line.itemId = 1202L; line.quantity = 1;
        line.snapshotJson = "{\"components\":[{\"compItemId\":1006,\"compType\":\"GAME_CARD\",\"quantity\":2,\"expireDays\":null},{\"compItemId\":1007,\"compType\":\"DRINK_CARD\",\"quantity\":1,\"expireDays\":null}]}";
        when(orderMapper.lock(55L, 1L, 11L)).thenReturn(order);
        when(paymentMapper.paid(1L, 11L, 55L)).thenReturn(19800L);
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of(line));
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void fulfillsFromTheOrderComponentSnapshotAndCompletesOrder() {
        service.fulfillOnlinePackageOrder(55L, 100L);

        assertEquals(2, order.status);
        assertNotNull(order.completedAt);
        assertNull(order.handlerId);
        verify(assetService).grantItemForBiz(1L, 11L, 88L, 1006L, 2L, "PACKAGE", "ORDER-55",
                "online:100:game", "在线支付套餐游戏卡入账", null);
        verify(assetService).grantItemForBiz(1L, 11L, 88L, 1007L, 1000L, "PACKAGE", "ORDER-55",
                "online:100:drink", "在线支付套餐酒卡入账", null);
        verify(orderMapper).updateById(order);
        verify(auditService).record("ORDER_ONLINE_FULFILL", "ORDER", 55L, 1, java.util.Map.of("onlinePaymentId", 100L));
    }

    @Test void alreadyCompletedOrderIsIdempotent() {
        order.status = 2;

        service.fulfillOnlinePackageOrder(55L, 100L);

        verifyNoInteractions(assetService, auditService);
        verify(orderMapper, never()).updateById(any(OrderEntity.class));
    }

    @Test void unpaidOrderCannotBeFulfilled() {
        when(paymentMapper.paid(1L, 11L, 55L)).thenReturn(0L);

        assertThrows(BusinessException.class, () -> service.fulfillOnlinePackageOrder(55L, 100L));

        verifyNoInteractions(assetService);
        verify(orderMapper, never()).updateById(any(OrderEntity.class));
    }

    @Test void otherOrderTypesCannotBeFulfilledAsOnlinePackage() {
        order.deliveryType = "PACKAGE_POS";

        assertThrows(BusinessException.class, () -> service.fulfillOnlinePackageOrder(55L, 100L));

        verifyNoInteractions(assetService);
    }

    @Test void onlineOrderCannotBePaidDeliveredOrRefundedByStaffFlow() {
        when(orderMapper.lock(55L, 1L, 11L)).thenReturn(order);

        assertThrows(BusinessException.class, () -> service.pay(55L,
                new com.somtop.modules.order.api.dto.OrderDtos.PayRequest("CASH", null, null, "手工收款"), "pay-key"));
        assertThrows(BusinessException.class, () -> service.deliver(55L));
        assertThrows(BusinessException.class, () -> service.cancel(55L, "取消", "cancel-key"));
        assertThrows(BusinessException.class, () -> service.refund(55L,
                new com.somtop.modules.order.api.dto.OrderDtos.RefundRequest(100L, "退款", "CASH", null), "refund-key"));

        verify(paymentMapper, never()).insert(any(com.somtop.modules.payment.domain.PaymentEntity.class));
        verifyNoInteractions(assetService);
    }
}
