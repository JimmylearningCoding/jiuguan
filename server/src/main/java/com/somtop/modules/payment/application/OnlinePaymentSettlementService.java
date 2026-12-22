package com.somtop.modules.payment.application;

import com.somtop.modules.payment.domain.OnlineCallbackEntity;
import com.somtop.modules.payment.domain.OnlinePaymentEntity;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.gateway.PaymentNotification;
import com.somtop.modules.payment.infrastructure.OnlineCallbackMapper;
import com.somtop.modules.payment.infrastructure.OnlinePaymentMapper;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class OnlinePaymentSettlementService {
    private final OnlinePaymentMapper payments;
    private final OnlineCallbackMapper callbacks;
    private final PaymentMapper ledger;

    public OnlinePaymentSettlementService(OnlinePaymentMapper payments, OnlineCallbackMapper callbacks, PaymentMapper ledger) {
        this.payments = payments;
        this.callbacks = callbacks;
        this.ledger = ledger;
    }

    /**
     * 在一个事务中完成：状态 CREATED→PAID、回调去重记录、写正式收款台账。
     * 返回值只代表本次是否从 CREATED 转成了 PAID；重复通知返回 false。
     */
    @Transactional
    public boolean markPaidAndRecord(OnlinePaymentEntity payment, PaymentNotification notice) {
        LocalDateTime paidAt = notice.paidAt() == null ? LocalDateTime.now() : notice.paidAt();
        int changed = payments.markPaid(payment.id, notice.providerTradeNo(), notice.channel(), paidAt);
        if (changed == 0) return false;

        String dedupeKey = notice.dedupeKey() == null || notice.dedupeKey().isBlank()
                ? "PAID:" + payment.outTradeNo : notice.dedupeKey();
        if (callbacks.findByDedupe(notice.provider(), dedupeKey) == null) {
            OnlineCallbackEntity callback = new OnlineCallbackEntity();
            callback.tenantId = payment.tenantId;
            callback.storeId = payment.storeId;
            callback.onlinePaymentId = payment.id;
            callback.provider = payment.provider;
            callback.outTradeNo = payment.outTradeNo;
            callback.providerTradeNo = notice.providerTradeNo();
            callback.dedupeKey = dedupeKey;
            callback.payloadJson = notice.rawPayload() == null || notice.rawPayload().isBlank() ? "{}" : notice.rawPayload();
            callback.signatureValid = 1;
            callback.processStatus = "PAID";
            callback.receivedAt = LocalDateTime.now();
            callback.processedAt = callback.receivedAt;
            callbacks.insert(callback);
        }

        String paymentKey = "online:" + payment.id;
        if (ledger.findByIdem(paymentKey) == null) {
            PaymentEntity p = new PaymentEntity();
            p.tenantId = payment.tenantId;
            p.storeId = payment.storeId;
            p.playerId = payment.playerId;
            p.bizType = "ORDER";
            p.bizId = String.valueOf(payment.orderId);
            p.method = payment.provider.toUpperCase(Locale.ROOT);
            p.amountCent = payment.amountCent;
            p.status = 1;
            p.operatorId = null;
            p.paidAt = paidAt;
            p.remark = "在线支付 " + payment.provider + " " + notice.providerTradeNo();
            p.idempotencyKey = paymentKey;
            ledger.insert(p);
        }
        return true;
    }
}
