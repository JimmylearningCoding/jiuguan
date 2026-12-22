package com.somtop.modules.payment.application;

import com.somtop.modules.payment.domain.OnlineCallbackEntity;
import com.somtop.modules.payment.domain.OnlinePaymentEntity;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.gateway.PaymentNotification;
import com.somtop.modules.payment.infrastructure.OnlineCallbackMapper;
import com.somtop.modules.payment.infrastructure.OnlinePaymentMapper;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class OnlinePaymentSettlementServiceTest {
    private final OnlinePaymentMapper payments = mock(OnlinePaymentMapper.class);
    private final OnlineCallbackMapper callbacks = mock(OnlineCallbackMapper.class);
    private final PaymentMapper ledger = mock(PaymentMapper.class);
    private final OnlinePaymentSettlementService service = new OnlinePaymentSettlementService(payments, callbacks, ledger);

    @Test void paidNotificationWritesOneLedgerEntryAndCallback() {
        OnlinePaymentEntity payment = payment("CREATED");
        LocalDateTime paidAt = LocalDateTime.of(2026, 12, 22, 23, 30);
        PaymentNotification notice = new PaymentNotification("mock", "OP55", "PT-55", 19800L, true,
                "MOCK", paidAt, "PAID:PT-55", "{}");
        when(payments.markPaid(100L, "PT-55", "MOCK", paidAt)).thenReturn(1);
        when(callbacks.findByDedupe("mock", "PAID:PT-55")).thenReturn(null);
        when(ledger.findByIdem("online:100")).thenReturn(null);

        assertTrue(service.markPaidAndRecord(payment, notice));

        ArgumentCaptor<PaymentEntity> ledgerCaptor = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(ledger).insert(ledgerCaptor.capture());
        PaymentEntity entry = ledgerCaptor.getValue();
        assertEquals("ORDER", entry.bizType);
        assertEquals("55", entry.bizId);
        assertEquals("MOCK", entry.method);
        assertEquals(19800L, entry.amountCent);
        assertEquals(1, entry.status);
        assertEquals(paidAt, entry.paidAt);
        assertEquals("online:100", entry.idempotencyKey);
        assertNull(entry.operatorId);

        ArgumentCaptor<OnlineCallbackEntity> callbackCaptor = ArgumentCaptor.forClass(OnlineCallbackEntity.class);
        verify(callbacks).insert(callbackCaptor.capture());
        OnlineCallbackEntity callback = callbackCaptor.getValue();
        assertEquals(100L, callback.onlinePaymentId);
        assertEquals("PAID:PT-55", callback.dedupeKey);
        assertEquals(1, callback.signatureValid);
        assertEquals("PAID", callback.processStatus);
    }

    @Test void duplicateSuccessfulCallbackDoesNotWriteLedgerAgain() {
        PaymentNotification notice = new PaymentNotification("mock", "OP55", "PT-55", 19800L, true,
                "MOCK", LocalDateTime.now(), "dup", "{}");
        when(payments.markPaid(any(), any(), any(), any())).thenReturn(0);

        assertFalse(service.markPaidAndRecord(payment("PAID"), notice));

        verifyNoInteractions(ledger, callbacks);
    }

    @Test void existingDedupeRecordDoesNotDuplicateCallbackButStillWritesMissingLedger() {
        PaymentNotification notice = new PaymentNotification("mock", "OP55", "PT-55", 19800L, true,
                "MOCK", LocalDateTime.now(), "same-key", "{}");
        when(payments.markPaid(any(), any(), any(), any())).thenReturn(1);
        when(callbacks.findByDedupe("mock", "same-key")).thenReturn(new OnlineCallbackEntity());
        when(ledger.findByIdem("online:100")).thenReturn(null);

        assertTrue(service.markPaidAndRecord(payment("CREATED"), notice));

        verify(callbacks, never()).insert(any(OnlineCallbackEntity.class));
        verify(ledger).insert(any(PaymentEntity.class));
    }

    private OnlinePaymentEntity payment(String status) {
        OnlinePaymentEntity p = new OnlinePaymentEntity();
        p.id = 100L; p.tenantId = 1L; p.storeId = 11L; p.playerId = 88L; p.customerId = 7L;
        p.orderId = 55L; p.bizType = "PACKAGE_ORDER"; p.bizId = "55"; p.outTradeNo = "OP55";
        p.provider = "mock"; p.amountCent = 19800L; p.status = status; p.fulfillStatus = "PENDING";
        return p;
    }
}
