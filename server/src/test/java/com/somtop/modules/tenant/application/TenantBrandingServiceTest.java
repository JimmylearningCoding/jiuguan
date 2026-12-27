package com.somtop.modules.tenant.application;

import com.somtop.common.exception.BusinessException;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantBrandingServiceTest {
    private final TenantMapper mapper = mock(TenantMapper.class);
    private final TenantBrandingService service = new TenantBrandingService(mapper);

    @Test void usesConfiguredBrandNameAndFallsBackToTenantName() {
        TenantEntity explicit = tenant("STARRIVER");
        explicit.brandName = "星河俱乐部";
        assertEquals("星河俱乐部", service.brandName(explicit));

        TenantEntity fallback = tenant("新品牌");
        assertEquals("新品牌", service.brandName(fallback));
    }

    @Test void resolvesBrandingByTenantCodeAndLegacyCodeAlias() {
        TenantEntity bode = tenant("博德酒馆");
        bode.code = "bode";
        bode.brandName = "博德酒馆";
        when(mapper.findByCode("bode")).thenReturn(bode);
        assertEquals("博德酒馆", service.branding("bode").get("brandName"));

        TenantEntity star = tenant("STARRIVER");
        star.code = "starriver";
        star.brandName = "STARRIVER";
        when(mapper.findByCode("somtop")).thenReturn(null);
        when(mapper.findByCode("starriver")).thenReturn(star);
        assertEquals("STARRIVER", service.branding("somtop").get("brandName"));
    }

    @Test void unknownTenantCodeIsRejected() {
        when(mapper.findByCode("missing")).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.branding("missing"));
    }

    private TenantEntity tenant(String name) {
        TenantEntity t = new TenantEntity();
        t.id = 1L; t.name = name;
        return t;
    }
}
