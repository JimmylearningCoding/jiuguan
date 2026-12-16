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

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    @SuppressWarnings("unchecked")
    void rankingsIncludeDirectPaymentsWalletConsumptionAndRefunds() throws Exception {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM pm_payment")) return List.of(Map.of("playerId", 10L, "amountCent", 1000L));
            if (sql.contains("FROM pm_refund")) return List.of(Map.of("playerId", 10L, "amountCent", 500L));
            if (sql.contains("FROM as_wallet_log") && sql.contains("direction=2")) return List.of(
                    Map.of("playerId", 10L, "amountCent", 2000L),
                    Map.of("playerId", 11L, "amountCent", 300L));
            if (sql.contains("FROM as_wallet_log") && sql.contains("direction=1")) return List.of(Map.of("playerId", 10L, "amountCent", 100L));
            if (sql.contains("FROM as_player")) return List.of(
                    Map.of("id", 10L, "sid", "P1", "name", "玩家一"),
                    Map.of("id", 11L, "sid", "P2", "name", "玩家二"));
            return List.of();
        });
        Method method = BusinessDataService.class.getDeclaredMethod("rankings", String.class, String.class, Long.class);
        method.setAccessible(true);
        List<Map<String, Object>> result = (List<Map<String, Object>>) method.invoke(service, "2026-12-01 00:00:00", "2026-12-16 23:59:59", null);

        assertEquals(2, result.size());
        assertEquals("P1", result.get(0).get("sid"));
        assertEquals(2400L, result.get(0).get("consumptionCent"));
        assertEquals("P2", result.get(1).get("sid"));
        assertEquals(300L, result.get(1).get("consumptionCent"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void fundDetailsMergeRechargePaymentAndRefundThenSortByTime() throws Exception {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM pm_recharge")) return List.of(fundRow("recharge-1", "RECHARGE", "2026-12-01 10:00:00"));
            if (sql.contains("FROM pm_refund")) return List.of(fundRow("refund-1", "REFUND", "2026-12-03 10:00:00"));
            if (sql.contains("FROM pm_payment")) return List.of(fundRow("payment-1", "PAYMENT", "2026-12-02 10:00:00"));
            return List.of();
        });
        Method method = BusinessDataService.class.getDeclaredMethod("fundDetails", String.class, String.class, Long.class);
        method.setAccessible(true);
        List<Map<String, Object>> result = (List<Map<String, Object>>) method.invoke(service, "2026-12-01 00:00:00", "2026-12-16 23:59:59", null);

        assertEquals(3, result.size());
        assertEquals("REFUND", result.get(0).get("bizType"));
        assertEquals("PAYMENT", result.get(1).get("bizType"));
        assertEquals("RECHARGE", result.get(2).get("bizType"));
        assertEquals("玩家一", result.get(0).get("playerName"));
    }

    private static Map<String, Object> fundRow(String id, String type, String createdAt) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id); row.put("bizType", type); row.put("bizId", "B1"); row.put("playerId", 10L);
        row.put("sid", "P1"); row.put("playerName", "玩家一"); row.put("method", "CASH"); row.put("amountCent", 1000L);
        row.put("bonusCent", null); row.put("status", 1); row.put("remark", "测试"); row.put("createdAt", createdAt);
        return row;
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
