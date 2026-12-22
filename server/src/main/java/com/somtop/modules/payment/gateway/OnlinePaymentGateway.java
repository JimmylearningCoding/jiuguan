package com.somtop.modules.payment.gateway;

import java.util.Map;

/** Provider-agnostic boundary. A Lakala adapter can implement this without changing order/payment services. */
public interface OnlinePaymentGateway {
    String provider();
    PaymentInitResult create(PaymentInitCommand command);
    PaymentQueryResult query(String outTradeNo);
    PaymentNotification verifyNotification(String rawBody, Map<String, String> headers);
}
