package com.somtop.modules.payment.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.payment.gateway.OnlinePaymentGateway;
import com.somtop.modules.tenant.application.StoreFeatureService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OnlinePaymentPolicy {
    private final boolean globalEnabled;
    private final String configuredProvider;
    private final List<OnlinePaymentGateway> gateways;
    private final StoreFeatureService storeFeatures;

    @Autowired
    public OnlinePaymentPolicy(@Value("${somtop.features.online-pay:false}") boolean globalEnabled,
                               @Value("${somtop.payment.provider:none}") String configuredProvider,
                               ObjectProvider<OnlinePaymentGateway> gateways,
                               StoreFeatureService storeFeatures) {
        this(globalEnabled, configuredProvider, gateways.orderedStream().toList(), storeFeatures);
    }

    OnlinePaymentPolicy(boolean globalEnabled, String configuredProvider, List<OnlinePaymentGateway> gateways,
                        StoreFeatureService storeFeatures) {
        this.globalEnabled = globalEnabled;
        this.configuredProvider = configuredProvider == null ? "none" : configuredProvider.trim().toLowerCase();
        this.gateways = gateways;
        this.storeFeatures = storeFeatures;
    }

    public String provider() { return configuredProvider; }
    public boolean isMock() { return "mock".equals(configuredProvider); }

    public OnlinePaymentGateway gateway() {
        if (configuredProvider.isBlank() || "none".equals(configuredProvider)) return null;
        return gateways.stream().filter(g -> configuredProvider.equalsIgnoreCase(g.provider())).findFirst().orElse(null);
    }

    public boolean isAvailable() {
        return globalEnabled && gateway() != null && storeFeatures.isEnabled("ONLINE_PAY");
    }

    public void requireAvailable() {
        if (!isAvailable()) throw new BusinessException(ErrorCode.FEATURE_OFFLINE, "在线支付暂未开通");
    }
}
