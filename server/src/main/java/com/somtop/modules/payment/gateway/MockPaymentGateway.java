package com.somtop.modules.payment.gateway;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Development/test provider. It is only created when somtop.payment.provider=mock. */
@Component
@ConditionalOnProperty(name = "somtop.payment.provider", havingValue = "mock")
public class MockPaymentGateway implements OnlinePaymentGateway {
    @Override public String provider() { return "mock"; }

    @Override
    public PaymentInitResult create(PaymentInitCommand command) {
        return new PaymentInitResult("MOCK-" + command.outTradeNo(), "MOCK",
                "mock://pay/" + command.outTradeNo(), command.expiresAt());
    }

    @Override
    public PaymentQueryResult query(String outTradeNo) {
        return new PaymentQueryResult(false, null, null, null, null);
    }

    @Override
    public PaymentNotification verifyNotification(String rawBody, Map<String, String> headers) {
        throw new BusinessException(ErrorCode.BAD_REQUEST, "模拟渠道不接收真实回调");
    }
}
