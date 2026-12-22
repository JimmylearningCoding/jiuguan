package com.somtop.modules.payment.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.payment.gateway.OnlinePaymentGateway;
import com.somtop.modules.tenant.application.StoreFeatureService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class OnlinePaymentPolicy {
    private final boolean globalEnabled;
    private final String configuredProvider;
    private final List<OnlinePaymentGateway> gateways;
    private final StoreFeatureService storeFeatures;
    private final Set<Long> mockCustomerIds;

    @Autowired
    public OnlinePaymentPolicy(@Value("${somtop.features.online-pay:false}") boolean globalEnabled,
                               @Value("${somtop.payment.provider:none}") String configuredProvider,
                               ObjectProvider<OnlinePaymentGateway> gateways,
                               @Value("${somtop.payment.mock-customer-ids:}") String mockCustomerIds,
                               StoreFeatureService storeFeatures) {
        this(globalEnabled, configuredProvider, gateways.orderedStream().toList(), mockCustomerIds, storeFeatures);
    }

    OnlinePaymentPolicy(boolean globalEnabled, String configuredProvider, List<OnlinePaymentGateway> gateways,
                        String mockCustomerIds, StoreFeatureService storeFeatures) {
        this.globalEnabled = globalEnabled;
        this.configuredProvider = configuredProvider == null ? "none" : configuredProvider.trim().toLowerCase();
        this.gateways = gateways;
        this.storeFeatures = storeFeatures;
        this.mockCustomerIds = parseIds(mockCustomerIds);
    }

    private Set<Long> parseIds(String raw) {
        if (raw == null || raw.isBlank()) return Set.of();
        try {
            return Arrays.stream(raw.split("[,\\s]+")).filter(s -> !s.isBlank()).map(Long::valueOf).collect(Collectors.toSet());
        } catch (NumberFormatException e) {
            return Set.of();
        }
    }

    public String provider() { return configuredProvider; }
    public boolean isMock() { return "mock".equals(configuredProvider); }

    public OnlinePaymentGateway gateway() {
        if (configuredProvider.isBlank() || "none".equals(configuredProvider)) return null;
        return gateways.stream().filter(g -> configuredProvider.equalsIgnoreCase(g.provider())).findFirst().orElse(null);
    }

    public boolean isAvailable() {
        if (!globalEnabled || gateway() == null || !storeFeatures.isEnabled("ONLINE_PAY")) return false;
        if (!"mock".equals(configuredProvider)) return true;
        // Mock is for controlled acceptance only. A missing/blank allowlist means nobody.
        return "customer".equals(TenantContext.audience()) && mockCustomerIds.contains(TenantContext.userId());
    }

    public void requireAvailable() {
        if (!isAvailable()) throw new BusinessException(ErrorCode.FEATURE_OFFLINE, "在线支付暂未开通");
    }
}
