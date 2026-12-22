package com.somtop.modules.payment.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.order.api.dto.OrderDtos.OrderDetailVO;
import com.somtop.modules.order.application.OrderService;
import com.somtop.modules.payment.api.dto.OnlinePaymentDtos.OnlinePaymentAvailability;
import com.somtop.modules.payment.api.dto.OnlinePaymentDtos.OnlinePaymentSession;
import com.somtop.modules.payment.gateway.OnlinePaymentGateway;
import com.somtop.modules.payment.gateway.PaymentInitCommand;
import com.somtop.modules.payment.gateway.PaymentInitResult;
import com.somtop.modules.payment.gateway.PaymentNotification;
import com.somtop.modules.payment.infrastructure.OnlinePaymentMapper;
import com.somtop.modules.payment.domain.OnlinePaymentEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;

@Service
public class OnlinePaymentService {
    private static final Logger log = LoggerFactory.getLogger(OnlinePaymentService.class);
    private final OnlinePaymentMapper payments;
    private final OnlinePaymentSettlementService settlement;
    private final OrderService orders;
    private final OnlinePaymentPolicy policy;
    private final String notifyUrl;
    private final String returnUrl;

    public OnlinePaymentService(OnlinePaymentMapper payments, OnlinePaymentSettlementService settlement,
                                OrderService orders, OnlinePaymentPolicy policy,
                                @Value("${somtop.payment.notify-url:}") String notifyUrl,
                                @Value("${somtop.payment.return-url:}") String returnUrl) {
        this.payments = payments;
        this.settlement = settlement;
        this.orders = orders;
        this.policy = policy;
        this.notifyUrl = notifyUrl == null ? "" : notifyUrl;
        this.returnUrl = returnUrl == null ? "" : returnUrl;
    }

    public OnlinePaymentAvailability availability() {
        boolean available = policy.isAvailable();
        return new OnlinePaymentAvailability(available, available ? policy.provider() : null, available && policy.isMock());
    }

    public OnlinePaymentSession createPackagePayment(Long customerId, Long packageId, String idemKey) {
        policy.requireAvailable();
        if (packageId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择套餐");
        OrderDetailVO created = orders.createOnlinePackageOrder(customerId, packageId, idemKey);
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        OnlinePaymentEntity existing = payments.findByBiz(tenant, store, "PACKAGE_ORDER", String.valueOf(created.order().id()));
        if (existing != null) {
            if ("CREATED".equals(existing.status) && (existing.payUrl == null || existing.payUrl.isBlank())) initGateway(existing);
            return session(reload(existing.id, tenant, store));
        }
        OnlinePaymentEntity payment = new OnlinePaymentEntity();
        payment.tenantId = tenant; payment.storeId = store;
        payment.playerId = created.order().playerId(); payment.customerId = customerId;
        payment.orderId = created.order().id(); payment.bizType = "PACKAGE_ORDER";
        payment.bizId = String.valueOf(payment.orderId); payment.outTradeNo = "OP" + payment.orderId;
        payment.provider = policy.provider(); payment.amountCent = created.order().totalCent();
        payment.status = "CREATED"; payment.fulfillStatus = "PENDING";
        payment.expiresAt = LocalDateTime.now().plusMinutes(15);
        try { payments.insert(payment); }
        catch (DuplicateKeyException e) {
            existing = payments.findByBiz(tenant, store, "PACKAGE_ORDER", payment.bizId);
            if (existing == null) throw e;
            if ("CREATED".equals(existing.status) && (existing.payUrl == null || existing.payUrl.isBlank())) initGateway(existing);
            return session(reload(existing.id, tenant, store));
        }
        initGateway(payment);
        return session(reload(payment.id, tenant, store));
    }

    private void initGateway(OnlinePaymentEntity payment) {
        OnlinePaymentGateway gateway = policy.gateway();
        if (gateway == null) throw new BusinessException(ErrorCode.FEATURE_OFFLINE, "在线支付渠道未配置");
        PaymentInitCommand command = new PaymentInitCommand(payment.outTradeNo, payment.amountCent,
                "星河酒馆套餐 #" + payment.orderId, payment.customerId, null, notifyUrl, returnUrl, payment.expiresAt);
        PaymentInitResult result = gateway.create(command);
        payments.updateInit(payment.id, result.providerTradeNo(), result.channel(), result.payUrl(),
                result.expiresAt() == null ? payment.expiresAt : result.expiresAt());
    }

    public OnlinePaymentSession getStatus(Long customerId, Long paymentId) {
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        OnlinePaymentEntity payment = payments.findForCustomer(tenant, store, customerId, paymentId);
        if (payment == null) throw new BusinessException(ErrorCode.NOT_FOUND, "在线支付单不存在");
        if ("PAID".equals(payment.status) && !"FULFILLED".equals(payment.fulfillStatus)) {
            ensureFulfilled(payment);
            payment = reload(payment.id, tenant, store);
        }
        return session(payment);
    }

    /** 开发/测试渠道的支付成功入口；真实渠道通过 verifyNotification 后调用 handleNotification。 */
    public OnlinePaymentSession mockPay(Long customerId, Long paymentId) {
        policy.requireAvailable();
        if (!policy.isMock()) throw new BusinessException(ErrorCode.FEATURE_OFFLINE, "当前渠道不支持模拟支付");
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        OnlinePaymentEntity payment = payments.findForCustomer(tenant, store, customerId, paymentId);
        if (payment == null) throw new BusinessException(ErrorCode.NOT_FOUND, "在线支付单不存在");
        if ("CREATED".equals(payment.status)) {
            PaymentNotification notice = new PaymentNotification("mock", payment.outTradeNo, "MOCK-" + payment.outTradeNo,
                    payment.amountCent, true, "MOCK", LocalDateTime.now(), "MOCK-PAID:" + payment.outTradeNo, "{}");
            handleNotification(notice);
        }
        return getStatus(customerId, paymentId);
    }

    /** 渠道适配器验签并规范化后的统一成功通知入口。 */
    public OnlinePaymentSession handleNotification(PaymentNotification notice) {
        if (notice == null || notice.outTradeNo() == null || notice.outTradeNo().isBlank())
            throw new BusinessException(ErrorCode.BAD_REQUEST, "支付通知缺少商户订单号");
        if (notice.amountCent() == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "支付通知缺少金额");
        OnlinePaymentEntity payment = payments.findByOutTradeNo(notice.outTradeNo());
        if (payment == null) throw new BusinessException(ErrorCode.NOT_FOUND, "在线支付单不存在");
        if (!payment.provider.equalsIgnoreCase(notice.provider())) throw new BusinessException(ErrorCode.BAD_REQUEST, "支付渠道不匹配");
        if (!payment.amountCent.equals(notice.amountCent())) throw new BusinessException(ErrorCode.BAD_REQUEST, "支付金额与订单金额不一致");
        if ("CLOSED".equals(payment.status) || "FAILED".equals(payment.status)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "支付单已关闭或失败");
        if (!notice.paid()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "暂只处理支付成功通知");

        TenantInfo previous = TenantContext.get();
        TenantContext.set(new TenantInfo(payment.tenantId, payment.storeId, 0L, "system", null));
        try {
            settlement.markPaidAndRecord(payment, notice);
            OnlinePaymentEntity current = payments.findByOutTradeNo(payment.outTradeNo);
            if ("PAID".equals(current.status)) ensureFulfilled(current);
            return session(reload(current.id, payment.tenantId, payment.storeId));
        } finally {
            if (previous == null) TenantContext.clear(); else TenantContext.set(previous);
        }
    }

    private void ensureFulfilled(OnlinePaymentEntity payment) {
        if (!"PAID".equals(payment.status) || "FULFILLED".equals(payment.fulfillStatus)) return;
        TenantInfo previous = TenantContext.get();
        TenantContext.set(new TenantInfo(payment.tenantId, payment.storeId, 0L, "system", null));
        try {
            orders.fulfillOnlinePackageOrder(payment.orderId, payment.id);
            payments.markFulfilled(payment.id, LocalDateTime.now());
        } catch (Exception e) {
            String message = e instanceof BusinessException ? e.getMessage() : e.getClass().getSimpleName();
            payments.markFulfillFailed(payment.id, message == null ? "权益发放失败" : message);
            log.warn("online payment fulfillment failed paymentId={} orderId={}: {}", payment.id, payment.orderId, message);
        } finally {
            if (previous == null) TenantContext.clear(); else TenantContext.set(previous);
        }
    }

    private OnlinePaymentEntity reload(Long id, Long tenant, Long store) {
        OnlinePaymentEntity p = payments.findForStore(tenant, store, id);
        if (p == null) throw new BusinessException(ErrorCode.NOT_FOUND, "在线支付单不存在");
        return p;
    }

    private OnlinePaymentSession session(OnlinePaymentEntity p) {
        return new OnlinePaymentSession(p.id, p.orderId, p.status, p.amountCent, p.provider, p.channel,
                p.payUrl, p.expiresAt, p.fulfillStatus);
    }
}
