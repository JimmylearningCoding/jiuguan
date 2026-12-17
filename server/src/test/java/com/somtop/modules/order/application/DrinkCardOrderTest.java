package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.infrastructure.ComponentMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.SkuMapper;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.order.api.dto.OrderDtos.*;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderItemEntity;
import com.somtop.modules.order.domain.OrderView;
import com.somtop.modules.order.infrastructure.OrderItemMapper;
import com.somtop.modules.order.infrastructure.OrderMapper;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.domain.RefundEntity;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import com.somtop.modules.payment.infrastructure.RefundMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.player.application.CustomerAppService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DrinkCardOrderTest {
    @Mock OrderMapper orderMapper;
    @Mock OrderItemMapper itemMapper;
    @Mock PaymentMapper paymentMapper;
    @Mock RefundMapper refundMapper;
    @Mock PlayerMapper playerMapper;
    @Mock ItemMapper catalogItemMapper;
    @Mock SkuMapper skuMapper;
    @Mock ComponentMapper componentMapper;
    @Mock AssetService assetService;
    @Mock AuditService auditService;
    @Mock ObjectMapper objectMapper;
    @Mock CustomerAppService customerAppService;
    @Mock MembershipMapper membershipMapper;
    @InjectMocks OrderService service;

    @BeforeEach void setUp() { TenantContext.set(new TenantInfo(1L, 11L, 7L, "dealer", 3L)); }
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void dealerOrdersAreScopedToAssignedTablesAndOtherTablesCannotBeDelivered() {
        MembershipView role = new MembershipView(); role.storeId = 11L; role.roleKey = "DEALER";
        when(membershipMapper.listByUser(1L, 7L)).thenReturn(List.of(role));
        when(orderMapper.pageForAssignedDealer(1L, 11L, 7L, null, null, 0, 20)).thenReturn(List.of());
        when(orderMapper.countForAssignedDealer(1L, 11L, 7L, null, null)).thenReturn(0L);
        assertEquals(0, service.page(null, null, 1, 20).total());
        verify(orderMapper, never()).page(any(), any(), any(), any(), anyInt(), anyInt());
        assertThrows(BusinessException.class, () -> service.requireDealerOrderScope(55L));
        when(orderMapper.countDealerOrderAccess(1L, 11L, 7L, 56L)).thenReturn(1L);
        service.requireDealerOrderScope(56L);
    }

    @Test void rejectsCashPaymentCancellationAndRefundForDrinkOrder() {
        OrderEntity order = drinkOrder();
        when(orderMapper.lock(55L, 1L, 11L)).thenReturn(order);

        assertThrows(BusinessException.class, () -> service.pay(55L,
                new PayRequest("CASH", null, null, "绕过"), "cash"));
        assertThrows(BusinessException.class, () -> service.cancel(55L, "取消", "cancel"));
        assertThrows(BusinessException.class, () -> service.refund(55L,
                new RefundRequest(100L, "退款", "CASH", null), "refund"));
        verify(paymentMapper, never()).insert(any(PaymentEntity.class));
        verify(refundMapper, never()).insert(any(RefundEntity.class));
        verifyNoInteractions(assetService);
    }

    @Test void currentTableSeatOverridesPreviouslyScannedBoothForDrinkDelivery() {
        when(customerAppService.currentSeat()).thenReturn(Map.of("tableName", "1号桌", "seatNo", 2));
        CreateOrderRequest req = new CreateOrderRequest(null, List.of(new ItemInput(1004L, 2004L, 1)),
                "BOOTH:9", "旧吧台", null);
        assertEquals("1号桌 2号座", service.drinkDeliveryPosition(req));
    }

    @Test void rejectsPaymentForLegacyPickupProductEvenWithReusedPaymentKey() throws Exception {
        OrderEntity order = drinkOrder();
        order.deliveryType = "PICKUP";
        order.totalCent = 2000L;
        when(orderMapper.lock(55L, 1L, 11L)).thenReturn(order);
        OrderItemEntity line = new OrderItemEntity();
        line.itemId = 1004L;
        line.snapshotJson = "{\"itemType\":\"PRODUCT\"}";
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of(line));
        when(objectMapper.readTree(line.snapshotJson)).thenReturn(new ObjectMapper().readTree(line.snapshotJson));

        assertThrows(BusinessException.class, () -> service.pay(55L,
                new PayRequest("CASH", null, null, "旧单"), "old-key"));
        verify(paymentMapper, never()).findByIdem(any());
        verify(paymentMapper, never()).insert(any(PaymentEntity.class));
        verifyNoInteractions(assetService);
    }

    @Test void deliversCardOrderWithoutCreatingOrCheckingCashPayment() {
        OrderEntity order = drinkOrder();
        when(orderMapper.lock(55L, 1L, 11L)).thenReturn(order);
        when(orderMapper.view(55L, 1L, 11L)).thenReturn(view(55L, 88L));
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        when(paymentMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        when(refundMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());

        OrderDetailVO result = service.deliver(55L);

        assertEquals(2, order.status);
        assertEquals(7L, order.handlerId);
        assertEquals(1000L, result.order().drinkCardUnits());
        verify(orderMapper).updateById(order);
        verify(paymentMapper, never()).paid(any(), any(), any());
    }

    @Test void rejectsStaffCreatingCashOrderForProduct() {
        PlayerEntity player = player(88L);
        when(playerMapper.findEntityBySid(1L, 11L, "S88")).thenReturn(player);
        ItemEntity product = new ItemEntity();
        product.id = 1004L; product.itemType = "PRODUCT"; product.sellStatus = 1;
        when(catalogItemMapper.findOne(1004L, 1L, 11L)).thenReturn(product);
        CreateOrderRequest req = new CreateOrderRequest("S88",
                List.of(new ItemInput(1004L, 2004L, 1)), "PICKUP", "吧台", "现金绕过");

        assertThrows(BusinessException.class, () -> service.createForStaff(req, "staff-cash"));
        verify(orderMapper, never()).insert(any(OrderEntity.class));
        verifyNoInteractions(assetService);
    }

    @Test void rejectsReuseOfCustomerIdempotencyKeyForDifferentItems() {
        PlayerEntity player = player(88L);
        when(playerMapper.lockByCustomer(1L, 11L, 7L)).thenReturn(player);
        OrderEntity previous = drinkOrder();
        when(orderMapper.findByIdem("drink:7:repeat")).thenReturn(previous);
        when(orderMapper.view(55L, 1L, 11L)).thenReturn(view(55L, 88L));
        OrderItemEntity oldItem = new OrderItemEntity();
        oldItem.itemId = 1005L; oldItem.skuId = 2005L; oldItem.quantity = 1; oldItem.unitPriceCent = 0L;
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of(oldItem));
        when(paymentMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        when(refundMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        CreateOrderRequest req = new CreateOrderRequest("another-player-is-ignored",
                List.of(new ItemInput(1004L, 2004L, 1)), "CASH", "座位", "重复键改商品");

        assertThrows(BusinessException.class, () -> service.createForCustomer(7L, req, "repeat"));
        verify(orderMapper, never()).insert(any(OrderEntity.class));
        verifyNoInteractions(assetService);
    }

    private OrderEntity drinkOrder() {
        OrderEntity order = new OrderEntity();
        order.id = 55L; order.tenantId = 1L; order.storeId = 11L; order.playerId = 88L;
        order.status = 1; order.totalCent = 0L; order.drinkCardItemId = 1003L; order.drinkCardUnits = 1000L;
        order.deliveryType = "DRINK_CARD";
        return order;
    }

    private PlayerEntity player(Long id) {
        PlayerEntity player = new PlayerEntity();
        player.id = id; player.tenantId = 1L; player.storeId = 11L; player.sid = "S88";
        return player;
    }

    private OrderView view(Long id, Long playerId) {
        OrderView view = new OrderView();
        view.id = id; view.playerId = playerId;
        view.status = 2; view.totalCent = 0L; view.drinkCardItemId = 1003L; view.drinkCardUnits = 1000L;
        view.deliveryType = "DRINK_CARD"; view.itemCount = 0;
        return view;
    }

    @Test void adminManagementRoleIsNotRestrictedToDealerTableAssignment() {
        TenantContext.set(new TenantInfo(1L, 11L, 5L, "admin", 5L));
        service.requireDealerOrderScope(55L);
        verify(orderMapper, never()).countDealerOrderAccess(1L, 11L, 5L, 55L);
    }

    @Test void notificationFeedBaselineReturnsLatestCursorWithoutOldOrders() {
        TenantContext.set(new TenantInfo(1L, 11L, 5L, "admin", 5L));
        when(orderMapper.latestOrderId(1L, 11L)).thenReturn(42L);
        var feed = service.notificationFeed(null);
        assertTrue(feed.baseline());
        assertEquals(42L, feed.latestId());
        assertTrue(feed.orders().isEmpty());
        verifyNoInteractions(itemMapper);
    }

    @Test void notificationFeedReturnsNewDrinkOrderDetailsForManagement() throws Exception {
        TenantContext.set(new TenantInfo(1L, 11L, 5L, "admin", 5L));
        OrderView view = view(43L, 88L);
        view.status = 1; view.sid = "S88"; view.playerName = "hzmTest"; view.productSummary = "矿泉水";
        view.deliveryPosition = "1号桌 1号座"; view.remark = "少冰"; view.createdAt = LocalDateTime.of(2026, 12, 15, 23, 0);
        OrderItemEntity line = new OrderItemEntity();
        line.itemId = 1004L; line.quantity = 2; line.snapshotJson = "{\"name\":\"矿泉水\"}";
        when(orderMapper.newDrinkOrders(1L, 11L, 42L, 50)).thenReturn(List.of(view));
        when(itemMapper.listByOrder(1L, 11L, 43L)).thenReturn(List.of(line));
        when(objectMapper.readTree(line.snapshotJson)).thenReturn(new ObjectMapper().readTree(line.snapshotJson));

        var feed = service.notificationFeed(42L);

        assertEquals(43L, feed.latestId());
        assertEquals(1, feed.orders().size());
        var order = feed.orders().get(0);
        assertEquals(43L, order.id());
        assertEquals("hzmTest", order.playerName());
        assertEquals("1号桌 1号座", order.deliveryPosition());
        assertEquals("少冰", order.remark());
        assertEquals("矿泉水", order.items().get(0).name());
        assertEquals(2, order.items().get(0).quantity());
    }

    @Test void dealerNotificationFeedUsesAssignedTableScope() {
        MembershipView role = new MembershipView(); role.storeId = 11L; role.roleKey = "DEALER";
        when(membershipMapper.listByUser(1L, 7L)).thenReturn(List.of(role));
        when(orderMapper.newDrinkOrdersForAssignedDealer(1L, 11L, 7L, 42L, 50)).thenReturn(List.of());
        var feed = service.notificationFeed(42L);
        assertEquals(42L, feed.latestId());
        assertTrue(feed.orders().isEmpty());
        verify(orderMapper, never()).newDrinkOrders(any(), any(), anyLong(), anyInt());
    }
}
