package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BusinessRecordServiceTest {
    @Mock JdbcTemplate jdbc;
    @Mock MembershipMapper memberships;
    BusinessRecordService service;

    @BeforeEach
    void setUp() {
        service = new BusinessRecordService(jdbc, new ObjectMapper(), memberships);
        TenantContext.set(new TenantInfo(1L, 11L, 9L, "admin", null));
    }

    @AfterEach
    void tearDown() { TenantContext.clear(); }

    @Test
    void appliesCombinedFiltersAndExclusiveEndDate() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        Map<String, Object> result = service.page("gift", 2, " 玩家 ", "2026-12-01", "2026-12-31", 2, 20);

        assertEquals(0L, result.get("total"));
        assertEquals(2, result.get("page"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), args.capture());
        assertTrue(sql.getValue().contains("x.recordType=?"));
        assertTrue(sql.getValue().contains("x.status=?"));
        assertTrue(sql.getValue().contains("x.playerName LIKE ?"));
        assertTrue(sql.getValue().contains("x.createdAt>=?"));
        assertTrue(sql.getValue().contains("x.createdAt<?"));
        List<Object> values = Arrays.asList(args.getValue());
        assertTrue(values.contains("GIFT"));
        assertTrue(values.contains(2));
        assertTrue(values.contains("%玩家%"));
        assertTrue(values.contains("2026-12-01 00:00:00"));
        assertTrue(values.contains("2027-01-01 00:00:00"));
    }

    @Test
    void rejectsOrdinaryDealerFromFullStoreRecords() {
        TenantContext.set(new TenantInfo(1L, 11L, 9L, "dealer", null));
        when(memberships.listByUser(1L, 9L)).thenReturn(List.of());

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.page("ALL", null, null, null, null, 1, 20));

        assertTrue(error.getMessage().contains("仅管理后台或本店店长可查"));
        verifyNoInteractions(jdbc);
    }

    @Test
    void giftRedemptionUsesActualSelectedOptions() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("recordType", "GIFT");
        row.put("selectedJson", "[\"徽章\",\"啤酒\"]");
        row.put("snapshotJson", null);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(1L);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.startsWith("SELECT x.*")) return new java.util.ArrayList<>(List.of(row));
            return List.of();
        });

        Map<String, Object> result = service.page("GIFT", null, null, null, null, 1, 20);
        Map<String, Object> decorated = ((List<Map<String, Object>>) result.get("rows")).get(0);

        assertEquals("徽章、啤酒", decorated.get("actualContent"));
        assertEquals("", decorated.get("historyNote"));
        assertFalse(decorated.containsKey("selectedJson"));
    }
}
