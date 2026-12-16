package com.somtop.modules.qr.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class QrCodeServiceTest {
    private QrCodeService service;

    @BeforeEach
    void setUp() {
        service = new QrCodeService(mock(JdbcTemplate.class), "https://huc.example.test", "release");
        TenantContext.set(new TenantInfo(1L, 11L, 1L, "admin", null));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void identicalQrContentIsServedFromMemoryCache() {
        byte[] first = service.storePng();
        byte[] second = service.storePng();
        assertSame(first, second, "second render should reuse the cached PNG bytes");
    }

    @Test
    void differentSizeOrContentDoesNotReuseAnotherCacheEntry() {
        byte[] small = service.png("https://huc.example.test/?storeId=11", 160);
        byte[] large = service.png("https://huc.example.test/?storeId=11", 320);
        byte[] other = service.png("https://huc.example.test/?storeId=12", 160);
        assertNotSame(small, large);
        assertNotSame(small, other);
        assertNotEquals(small.length, large.length);
    }
}
