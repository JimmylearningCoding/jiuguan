package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.item.domain.ComponentEntity;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.domain.SkuEntity;
import com.somtop.modules.item.infrastructure.ComponentMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.SkuMapper;
import com.somtop.modules.order.api.dto.OrderDtos.OrderDetailVO;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderItemEntity;
import com.somtop.modules.order.domain.OrderView;
import com.somtop.modules.order.infrastructure.OrderItemMapper;
import com.somtop.modules.order.infrastructure.OrderMapper;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import com.somtop.modules.payment.infrastructure.RefundMapper;
import com.somtop.modules.player.application.CustomerAppService;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.qr.application.QrCodeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OnlinePackageOrderTest {
    private OrderMapper orderMapper;
    private OrderItemMapper itemMapper;
    private PaymentMapper paymentMapper;
    private RefundMapper refundMapper;
    private PlayerMapper playerMapper;
    private ItemMapper itemMapperCatalog;
    private SkuMapper skuMapper;
    private ComponentMapper componentMapper;
    private AssetService assetService;
    private AuditService auditService;
    private OrderService service;
    private ItemEntity packageItem;

    @BeforeEach void setUp() {
        orderMapper = mock(OrderMapper.class);
        itemMapper = mock(OrderItemMapper.class);
        paymentMapper = mock(PaymentMapper.class);
        refundMapper = mock(RefundMapper.class);
        playerMapper = mock(PlayerMapper.class);
        itemMapperCatalog = mock(ItemMapper.class);
        skuMapper = mock(SkuMapper.class);
        componentMapper = mock(ComponentMapper.class);
        assetService = mock(AssetService.class);
        auditService = mock(AuditService.class);
        service = new OrderService(orderMapper, itemMapper, paymentMapper, refundMapper, playerMapper, itemMapperCatalog,
                skuMapper, componentMapper, assetService, auditService, new ObjectMapper(), mock(QrCodeService.class),
                mock(CustomerAppService.class), mock(MembershipMapper.class));
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "customer", null));

        PlayerEntity player = new PlayerEntity();
        player.id = 88L; player.sid = "S88"; player.name = "测试玩家";
        when(playerMapper.lockByCustomer(1L, 11L, 7L)).thenReturn(player);

        packageItem = new ItemEntity();
        packageItem.id = 1202L; packageItem.tenantId = 1L; packageItem.storeId = 11L;
        packageItem.itemType = "PACKAGE"; packageItem.name = "双卡套餐"; packageItem.sellStatus = 1; packageItem.unit = "份";
        ItemEntity game = new ItemEntity(); game.id = 1006L; game.itemType = "GAME_CARD"; game.name = "游戏卡"; game.sellStatus = 1;
        ItemEntity drink = new ItemEntity(); drink.id = 1007L; drink.itemType = "DRINK_CARD"; drink.name = "酒卡"; drink.sellStatus = 1;
        ComponentEntity gameComp = new ComponentEntity(); gameComp.compItemId = 1006L; gameComp.compType = "GAME_CARD"; gameComp.quantity = 2;
        ComponentEntity drinkComp = new ComponentEntity(); drinkComp.compItemId = 1007L; drinkComp.compType = "DRINK_CARD"; drinkComp.quantity = 1;
        SkuEntity sku = new SkuEntity(); sku.id = 2202L; sku.itemId = 1202L; sku.cashPriceCent = 19800L;

        when(itemMapperCatalog.findOne(1202L, 1L, 11L)).thenReturn(packageItem);
        when(itemMapperCatalog.listSelling(1L, 11L)).thenReturn(List.of(packageItem));
        when(componentMapper.listByPackage(1L, 11L, 1202L)).thenReturn(List.of(gameComp, drinkComp));
        when(skuMapper.listByItem(1L, 11L, 1202L)).thenReturn(List.of(sku));
        when(skuMapper.findOne(2202L, 1L, 11L, 1202L)).thenReturn(sku);
        when(itemMapperCatalog.findOne(1006L, 1L, 11L)).thenReturn(game);
        when(itemMapperCatalog.findOne(1007L, 1L, 11L)).thenReturn(drink);
        doAnswer(inv -> { ((OrderEntity) inv.getArgument(0)).id = 55L; return 1; }).when(orderMapper).insert(any(OrderEntity.class));
        when(orderMapper.view(55L, 1L, 11L)).thenReturn(orderView());
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        when(paymentMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
        when(refundMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of());
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void createsPendingOnlinePackageOrderWithServerPriceAndComponentSnapshot() {
        OrderDetailVO result = service.createOnlinePackageOrder(7L, 1202L, "idem-1");

        ArgumentCaptor<OrderEntity> orderCaptor = ArgumentCaptor.forClass(OrderEntity.class);
        verify(orderMapper).insert(orderCaptor.capture());
        OrderEntity created = orderCaptor.getValue();
        assertEquals("PACKAGE_ONLINE", created.deliveryType);
        assertEquals(0, created.status);
        assertEquals(19800L, created.totalCent);
        assertEquals(88L, created.playerId);
        assertEquals(7L, created.operatorId);
        assertNull(created.handlerId);
        assertEquals("online:7:idem-1", created.idempotencyKey);
        verifyNoInteractions(assetService);
        verify(paymentMapper, never()).insert(any(PaymentEntity.class));

        ArgumentCaptor<OrderItemEntity> itemCaptor = ArgumentCaptor.forClass(OrderItemEntity.class);
        verify(itemMapper).insert(itemCaptor.capture());
        assertTrue(itemCaptor.getValue().snapshotJson.contains("\"components\""));
        assertTrue(itemCaptor.getValue().snapshotJson.contains("\"compType\":\"GAME_CARD\""));
        assertEquals(55L, result.order().id());
    }

    @Test void sameIdempotencyKeyReturnsTheExistingOnlineOrderWithoutAnotherInsert() {
        service.createOnlinePackageOrder(7L, 1202L, "idem-1");
        OrderEntity previous = new OrderEntity();
        previous.id = 55L; previous.tenantId = 1L; previous.storeId = 11L; previous.playerId = 88L;
        previous.deliveryType = "PACKAGE_ONLINE"; previous.status = 0; previous.totalCent = 19800L;
        when(orderMapper.findByIdem("online:7:idem-1")).thenReturn(previous);
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of(new OrderItemEntity()));
        when(orderMapper.view(55L, 1L, 11L)).thenReturn(orderView());
        // The replay must contain the same package line as the original request.
        OrderItemEntity old = new OrderItemEntity(); old.itemId = 1202L; old.skuId = 2202L; old.quantity = 1;
        when(itemMapper.listByOrder(1L, 11L, 55L)).thenReturn(List.of(old));
        OrderDetailVO second = service.createOnlinePackageOrder(7L, 1202L, "idem-1");
        assertEquals(55L, second.order().id());
        verify(orderMapper, times(1)).insert(any(OrderEntity.class));
    }

    private OrderView orderView() {
        OrderView v = new OrderView();
        v.id = 55L; v.playerId = 88L; v.sid = "S88"; v.playerName = "测试玩家"; v.status = 0; v.totalCent = 19800L;
        v.deliveryType = "PACKAGE_ONLINE"; v.productSummary = "双卡套餐"; v.itemCount = 1;
        return v;
    }
}
