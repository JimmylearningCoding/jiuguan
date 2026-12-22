package com.somtop.modules.payment.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.order.api.dto.OrderDtos.OrderDetailVO;
import com.somtop.modules.order.api.dto.OrderDtos.OrderVO;
import com.somtop.modules.order.application.OrderService;
import com.somtop.modules.payment.domain.OnlinePaymentEntity;
import com.somtop.modules.payment.gateway.OnlinePaymentGateway;
import com.somtop.modules.payment.gateway.PaymentInitCommand;
import com.somtop.modules.payment.gateway.PaymentInitResult;
import com.somtop.modules.payment.gateway.PaymentNotification;
import com.somtop.modules.payment.infrastructure.OnlinePaymentMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OnlinePaymentServiceTest {
    private final OnlinePaymentMapper payments = mock(OnlinePaymentMapper.class);
    private final OnlinePaymentSettlementService settlement = mock(OnlinePaymentSettlementService.class);
    private final OrderService orders = mock(OrderService.class);
    private final OnlinePaymentPolicy policy = mock(OnlinePaymentPolicy.class);
    private final OnlinePaymentGateway gateway = mock(OnlinePaymentGateway.class);
    private OnlinePaymentService service;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "customer", null));
        when(policy.gateway()).thenReturn(gateway);
        when(policy.provider()).thenReturn("mock");
        when(policy.isMock()).thenReturn(true);
        service = new OnlinePaymentService(payments, settlement, orders, policy, "", "");
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void createUsesServerOrderAmountAndIsIdempotentAcrossRetries() {
        OrderDetailVO detail = orderDetail(55L, 88L, 19800L);
        when(orders.createOnlinePackageOrder(7L, 1202L, "same-key")).thenReturn(detail);
        OnlinePaymentEntity existing = payment(100L, "CREATED", "PENDING");
        existing.payUrl = "mock://pay/OP55";
        when(payments.findByBiz(1L, 11L, "PACKAGE_ORDER", "55")).thenReturn(null, existing);
        when(payments.findForStore(1L, 11L, 100L)).thenReturn(existing);
        doAnswer(inv -> { ((OnlinePaymentEntity) inv.getArgument(0)).id = 100L; return 1; })
                .when(payments).insert(any(OnlinePaymentEntity.class));
        when(gateway.create(any())).thenReturn(new PaymentInitResult("PT-55", "MOCK", "mock://pay/OP55", LocalDateTime.now().plusMinutes(15)));

        var first = service.createPackagePayment(7L, 1202L, "same-key");
        var second = service.createPackagePayment(7L, 1202L, "same-key");

        ArgumentCaptor<OnlinePaymentEntity> inserted = ArgumentCaptor.forClass(OnlinePaymentEntity.class);
        verify(payments).insert(inserted.capture());
        assertEquals(19800L, inserted.getValue().amountCent);
        assertEquals("OP55", inserted.getValue().outTradeNo);
        assertEquals("PACKAGE_ORDER", inserted.getValue().bizType);
        assertEquals(55L, inserted.getValue().orderId);
        ArgumentCaptor<PaymentInitCommand> command = ArgumentCaptor.forClass(PaymentInitCommand.class);
        verify(gateway).create(command.capture());
        assertEquals(19800L, command.getValue().amountCent());
        assertEquals("OP55", command.getValue().outTradeNo());
        verify(payments).updateInit(eq(100L), eq("PT-55"), eq("MOCK"), eq("mock://pay/OP55"), any());
        assertEquals(100L, first.id());
        assertEquals(100L, second.id());
        assertEquals(19800L, second.amountCent());
    }

    @Test void featureOffStopsBeforeCreatingOrder() {
        doThrow(new BusinessException(ErrorCode.FEATURE_OFFLINE, "在线支付暂未开通")).when(policy).requireAvailable();

        assertThrows(BusinessException.class, () -> service.createPackagePayment(7L, 1202L, "key"));

        verifyNoInteractions(orders, payments, gateway);
    }

    @Test void notificationAmountMismatchIsRejectedBeforeSettlement() {
        when(payments.findByOutTradeNo("OP55")).thenReturn(payment(100L, "CREATED", "PENDING"));
        PaymentNotification notice = new PaymentNotification("mock", "OP55", "PT-55", 100L, true,
                "MOCK", LocalDateTime.now(), "k", "{}");

        assertThrows(BusinessException.class, () -> service.handleNotification(notice));

        verifyNoInteractions(settlement, orders);
    }

    @Test void notificationMarksPaidAndFulfillsOnce() {
        OnlinePaymentEntity created = payment(100L, "CREATED", "PENDING");
        OnlinePaymentEntity paid = payment(100L, "PAID", "PENDING");
        OnlinePaymentEntity fulfilled = payment(100L, "PAID", "FULFILLED");
        when(payments.findByOutTradeNo("OP55")).thenReturn(created, paid);
        when(payments.findForStore(1L, 11L, 100L)).thenReturn(fulfilled);
        when(settlement.markPaidAndRecord(created, notice())).thenReturn(true);
        when(payments.markFulfilled(eq(100L), any())).thenReturn(1);

        var session = service.handleNotification(notice());

        verify(settlement).markPaidAndRecord(eq(created), any());
        verify(orders).fulfillOnlinePackageOrder(55L, 100L);
        verify(payments).markFulfilled(eq(100L), any());
        assertEquals("PAID", session.status());
        assertEquals("FULFILLED", session.fulfillStatus());
        assertEquals("customer", TenantContext.audience(), "the original tenant context must be restored");
    }

    @Test void paidButPendingFulfilmentIsRetriedWhenCustomerQueries() {
        OnlinePaymentEntity paid = payment(100L, "PAID", "PENDING");
        OnlinePaymentEntity fulfilled = payment(100L, "PAID", "FULFILLED");
        when(payments.findForCustomer(1L, 11L, 7L, 100L)).thenReturn(paid);
        when(payments.findForStore(1L, 11L, 100L)).thenReturn(fulfilled);
        when(payments.markFulfilled(eq(100L), any())).thenReturn(1);

        var session = service.getStatus(7L, 100L);

        verify(orders).fulfillOnlinePackageOrder(55L, 100L);
        assertEquals("FULFILLED", session.fulfillStatus());
    }

    @Test void fulfilmentFailureKeepsThePaymentPaidForRetry() {
        OnlinePaymentEntity paid = payment(100L, "PAID", "PENDING");
        when(payments.findForCustomer(1L, 11L, 7L, 100L)).thenReturn(paid);
        when(payments.findForStore(1L, 11L, 100L)).thenReturn(paid);
        doThrow(new BusinessException(ErrorCode.BUSINESS_ERROR, "发卡暂时失败"))
                .when(orders).fulfillOnlinePackageOrder(55L, 100L);

        var session = service.getStatus(7L, 100L);

        verify(payments).markFulfillFailed(100L, "发卡暂时失败");
        verify(payments, never()).markFulfilled(any(), any());
        assertEquals("PAID", session.status());
        assertEquals("PENDING", session.fulfillStatus(), "the stale object is returned but the DB remains paid for retry");
    }

    private PaymentNotification notice() {
        return new PaymentNotification("mock", "OP55", "PT-55", 19800L, true, "MOCK",
                LocalDateTime.of(2026, 12, 22, 23, 30), "PAID:PT-55", "{}");
    }

    private OnlinePaymentEntity payment(Long id, String status, String fulfillStatus) {
        OnlinePaymentEntity p = new OnlinePaymentEntity();
        p.id = id; p.tenantId = 1L; p.storeId = 11L; p.playerId = 88L; p.customerId = 7L;
        p.orderId = 55L; p.bizType = "PACKAGE_ORDER"; p.bizId = "55"; p.outTradeNo = "OP55";
        p.provider = "mock"; p.amountCent = 19800L; p.status = status; p.fulfillStatus = fulfillStatus;
        p.expiresAt = LocalDateTime.now().plusMinutes(15);
        return p;
    }

    private OrderDetailVO orderDetail(Long id, Long playerId, Long totalCent) {
        OrderVO vo = new OrderVO(id, playerId, "S88", "测试玩家", 0, totalCent, null, 0L,
                0L, 0L, "PACKAGE_ONLINE", null, null, "套餐", 1, null, null, null, null, null);
        return new OrderDetailVO(vo, List.of(), List.of(), List.of());
    }
}
