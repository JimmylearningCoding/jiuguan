package com.somtop.modules.finance.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BusinessDataServiceTest {
    @Mock JdbcTemplate jdbc;
    BusinessDataService service;

    @BeforeEach
    void setUp() {
        service = new BusinessDataService(jdbc);
        TenantContext.set(new TenantInfo(1L, 11L, 1L, "admin", null));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void unknownPlayerSidFailsInsteadOfFallingBackToAllPlayers() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.summary("2026-12-01", "2026-12-02", "NOT_A_PLAYER", ""));
        assertTrue(error.getMessage().contains("未找到玩家 SID"));
        verify(jdbc, times(1)).queryForList(anyString(), any(Object[].class));
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void unknownNicknameFailsInsteadOfFallingBackToAllPlayers() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.summary("2026-12-01", "2026-12-02", "", "nobody-here"));
        assertTrue(error.getMessage().contains("未找到昵称匹配的玩家"));
        verify(jdbc, times(1)).queryForList(anyString(), any(Object[].class));
        verifyNoMoreInteractions(jdbc);
    }
}
