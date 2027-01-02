package com.somtop.modules.player.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.tenant.application.TenantBrandingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerAppServiceTest {
    @Mock JdbcTemplate jdbc;
    @Mock PlayerMapper playerMapper;
    @Mock CustomerMapper customerMapper;
    @Mock AssetService assetService;
    @Mock TenantBrandingService tenantBranding;
    CustomerAppService service;

    @BeforeEach
    void setUp() {
        service = new CustomerAppService(jdbc, playerMapper, customerMapper, assetService, new ObjectMapper(), tenantBranding);
        TenantContext.set(new TenantInfo(1L, 11L, 9L, "customer", null));
    }

    @AfterEach
    void tearDown() { TenantContext.clear(); }

    @Test
    void trimsNicknameAndSynchronizesOnlyCurrentStorePlayer() {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        service.updateProfile("  新昵称  ", "/uploads/avatar.jpg");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(2)).update(sql.capture(), args.capture());
        List<String> statements = sql.getAllValues();
        List<Object[]> values = args.getAllValues();
        assertTrue(statements.get(0).contains("UPDATE id_customer"));
        assertArrayEquals(new Object[]{"新昵称", "/uploads/avatar.jpg", 9L, 1L}, values.get(0));
        assertTrue(statements.get(1).contains("UPDATE as_player"));
        assertTrue(statements.get(1).contains("store_id=?"));
        assertFalse(statements.get(1).contains("sid="));
        assertArrayEquals(new Object[]{"新昵称", "/uploads/avatar.jpg", 1L, 11L, 9L}, values.get(1));
    }

    @Test
    void rejectsBlankOrOverlongNicknameWithoutWriting() {
        assertThrows(BusinessException.class, () -> service.updateProfile("  ", null));
        assertThrows(BusinessException.class, () -> service.updateProfile("一二三四五六七八九十一二三四五六七八九十一", null));
        verifyNoInteractions(jdbc);
    }
}
