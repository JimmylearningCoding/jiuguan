package com.somtop.modules.payment.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.payment.gateway.OnlinePaymentGateway;
import com.somtop.modules.tenant.application.StoreFeatureService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OnlinePaymentPolicyTest {
    @BeforeEach void setUp() { TenantContext.set(new TenantInfo(1L, 11L, 7L, "customer", null)); }
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void requiresGlobalSwitchStoreFeatureAndConfiguredGateway() {
        OnlinePaymentGateway gateway = mock(OnlinePaymentGateway.class);
        when(gateway.provider()).thenReturn("mock");
        StoreFeatureService features = mock(StoreFeatureService.class);
        when(features.isEnabled("ONLINE_PAY")).thenReturn(true);

        OnlinePaymentPolicy on = new OnlinePaymentPolicy(true, "mock", List.of(gateway), "7", features);
        assertTrue(on.isAvailable());
        assertEquals(gateway, on.gateway());

        OnlinePaymentPolicy globalOff = new OnlinePaymentPolicy(false, "mock", List.of(gateway), "7", features);
        assertFalse(globalOff.isAvailable());
        assertThrows(BusinessException.class, globalOff::requireAvailable);

        when(features.isEnabled("ONLINE_PAY")).thenReturn(false);
        assertFalse(on.isAvailable());
        assertThrows(BusinessException.class, on::requireAvailable);
    }

    @Test void unavailableWhenProviderHasNoAdapter() {
        StoreFeatureService features = mock(StoreFeatureService.class);
        when(features.isEnabled("ONLINE_PAY")).thenReturn(true);
        OnlinePaymentPolicy policy = new OnlinePaymentPolicy(true, "none", List.of(), "7", features);
        assertFalse(policy.isAvailable());
        assertNull(policy.gateway());
    }

    @Test void mockRequiresExplicitCustomerAllowlist() {
        OnlinePaymentGateway gateway = mock(OnlinePaymentGateway.class);
        when(gateway.provider()).thenReturn("mock");
        StoreFeatureService features = mock(StoreFeatureService.class);
        when(features.isEnabled("ONLINE_PAY")).thenReturn(true);

        OnlinePaymentPolicy blank = new OnlinePaymentPolicy(true, "mock", List.of(gateway), "", features);
        assertFalse(blank.isAvailable(), "blank allowlist must fail closed");

        OnlinePaymentPolicy wrong = new OnlinePaymentPolicy(true, "mock", List.of(gateway), "8,9", features);
        assertFalse(wrong.isAvailable());
        assertThrows(BusinessException.class, wrong::requireAvailable);

        OnlinePaymentPolicy allowed = new OnlinePaymentPolicy(true, "mock", List.of(gateway), "2, 7, 8", features);
        assertTrue(allowed.isAvailable());
    }
}
