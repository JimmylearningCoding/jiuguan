package com.somtop.modules.gift.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.gift.api.dto.GiftDtos.GiftContentRequest;
import com.somtop.modules.gift.api.dto.GiftDtos.GiftRequest;
import com.somtop.modules.gift.api.dto.GiftDtos.RewardProductRequest;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GiftServiceTest {
    @Mock JdbcTemplate jdbc;
    @Mock AssetService assetService;
    @Mock AuditService auditService;
    @Mock PlayerMapper playerMapper;
    @Mock ObjectMapper objectMapper;
    GiftService service;

    @BeforeEach
    void setUp() {
        service = new GiftService(jdbc, assetService, auditService, playerMapper, objectMapper, mock(com.somtop.modules.identity.infrastructure.MembershipMapper.class));
        TenantContext.set(new TenantInfo(1L, 11L, 9L, "admin", null));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createsRewardProductWithDefaultsAndAudit() {
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            KeyHolder keys = invocation.getArgument(1);
            keys.getKeyList().add(Map.of("GENERATED_KEY", 55L));
            return 1;
        });

        Map<String, Object> result = service.createRewardProduct(new RewardProductRequest("测试徽章", null, 3, null, null));

        assertEquals(55L, ((Number) result.get("id")).longValue());
        verify(auditService).record(eq("REWARD_PRODUCT_CREATE"), eq("REWARD_PRODUCT"), eq(55L), eq(1), anyMap());
    }

    @Test
    void updatingRewardProductStockWritesStockAdjustmentLog() {
        Map<String, Object> old = new LinkedHashMap<>();
        old.put("id", 1L); old.put("name", "徽章"); old.put("unit", "枚");
        old.put("stock", 3); old.put("allowRedeem", 1); old.put("status", 1);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(old));
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        service.updateRewardProduct(1L, new RewardProductRequest("徽章", "枚", 5, 1, 1));

        verify(auditService).record(eq("REWARD_PRODUCT_UPDATE"), eq("REWARD_PRODUCT"), eq(1L), eq(1), anyMap());
        verify(jdbc).update(contains("INSERT INTO mk_reward_product_log"), any(Object[].class));
    }

    @Test
    void rejectsLegacyTicketGiftContent() {
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            KeyHolder keys = invocation.getArgument(1);
            keys.getKeyList().add(Map.of("GENERATED_KEY", 100L));
            return 1;
        });

        assertThrows(BusinessException.class, () -> service.createGift(new GiftRequest(
                "旧类型礼包", "GENERAL", "", "", "份", 1,
                List.of(new GiftContentRequest("TICKET", 1001L, 1, 30)), null)));
    }
}
