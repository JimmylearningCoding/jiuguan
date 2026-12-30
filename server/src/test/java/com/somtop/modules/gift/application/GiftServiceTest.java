package com.somtop.modules.gift.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.gift.api.dto.GiftDtos.GiftContentRequest;
import com.somtop.modules.gift.api.dto.GiftDtos.GiftRequest;
import com.somtop.modules.gift.api.dto.GiftDtos.IssueRequest;
import com.somtop.modules.gift.api.dto.GiftDtos.RewardProductRequest;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.domain.PlayerEntity;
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
    @Mock MembershipMapper memberships;
    GiftService service;

    @BeforeEach
    void setUp() {
        service = new GiftService(jdbc, assetService, auditService, playerMapper, objectMapper, memberships);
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

    @Test
    void deletesUnreferencedGiftWithAudit() {
        when(jdbc.queryForList(contains("SELECT id,name FROM mk_gift WHERE id="), any(Object[].class)))
                .thenReturn(List.of(new LinkedHashMap<>(Map.of("id", 7L, "name", "未使用礼包"))));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        service.deleteGift(7L);

        verify(jdbc).update(contains("SET status=0,deleted_at=NOW(3)"), any(Object[].class));
        verify(auditService).record(eq("GIFT_DELETE"), eq("GIFT"), eq(7L), eq(1), anyMap());
    }

    @Test
    void explainsWhyReferencedGiftCannotBeDeleted() {
        when(jdbc.queryForList(contains("SELECT id,name FROM mk_gift WHERE id="), any(Object[].class)))
                .thenReturn(List.of(new LinkedHashMap<>(Map.of("id", 7L, "name", "历史礼包"))));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(2L, 0L, 0L, 0L);

        BusinessException error = assertThrows(BusinessException.class, () -> service.deleteGift(7L));

        assertTrue(error.getMessage().contains("玩家持有或历史礼包 2 份"));
        assertTrue(error.getMessage().contains("可先停用礼包"));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void replaysBatchIssueWithoutCreatingMoreVouchers() {
        List<Map<String, Object>> issued = List.of(
                new LinkedHashMap<>(Map.of("id", 1L, "code", "GIFT-000001", "giftId", 9L, "playerSid", "P001", "status", 0)),
                new LinkedHashMap<>(Map.of("id", 2L, "code", "GIFT-000002", "giftId", 9L, "playerSid", "P001", "status", 0)));
        when(jdbc.queryForList(contains("v.idempotency_key=?"), any(Object[].class))).thenReturn(issued);

        Map<String, Object> result = service.issue("batch-1", new IssueRequest("P001", 9L, 30, "测试", 2));

        assertEquals(2, result.get("quantity"));
        assertEquals(issued, result.get("vouchers"));
        verify(jdbc, never()).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
        verifyNoInteractions(playerMapper);
    }

    @Test
    void createsRequestedBatchWithDistinctCodes() throws Exception {
        List<Map<String, Object>> issued = List.of(
                new LinkedHashMap<>(Map.of("id", 1L, "code", "GIFT-000001", "giftId", 9L, "playerSid", "P001", "status", 0)),
                new LinkedHashMap<>(Map.of("id", 2L, "code", "GIFT-000002", "giftId", 9L, "playerSid", "P001", "status", 0)),
                new LinkedHashMap<>(Map.of("id", 3L, "code", "GIFT-000003", "giftId", 9L, "playerSid", "P001", "status", 0)));
        int[] idemQuery = {0};
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("v.idempotency_key=?")) return idemQuery[0]++ == 0 ? List.of() : issued;
            if (sql.contains("FROM mk_gift WHERE id=")) return List.of(new LinkedHashMap<>(Map.of("id", 9L, "name", "测试礼包", "status", 1)));
            if (sql.contains("FROM mk_gift_content")) return List.of(new LinkedHashMap<>(Map.of("rewardType", "GAME_CARD", "rewardItemId", 100L, "quantity", 1)));
            throw new AssertionError("Unexpected query: " + sql);
        });
        PlayerEntity player = new PlayerEntity(); player.id = 33L; player.sid = "P001";
        when(playerMapper.findEntityBySid(1L, 11L, "P001")).thenReturn(player);
        when(jdbc.queryForObject(contains("WHERE code=?"), eq(Integer.class), any(Object[].class))).thenReturn(0);
        when(objectMapper.writeValueAsString(any())).thenReturn("[]");
        long[] generatedId = {0};
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            KeyHolder keys = invocation.getArgument(1);
            keys.getKeyList().add(Map.of("GENERATED_KEY", ++generatedId[0]));
            return 1;
        });

        Map<String, Object> result = service.issue("batch-3", new IssueRequest("P001", 9L, 30, "批量测试", 3));

        assertEquals(3, result.get("quantity"));
        verify(jdbc, times(3)).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
        verify(jdbc, times(3)).queryForObject(contains("WHERE code=?"), eq(Integer.class), any(Object[].class));
    }

    @Test
    void choiceRedemptionReplaysSameIdempotencyKey() {
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 9L)).thenReturn(List.of(manager));
        Map<String, Object> done = new LinkedHashMap<>(Map.of("voucherId", 8L, "code", "GIFT-000008", "status", 1, "giftName", "自选礼包"));
        when(jdbc.queryForList(contains("r.idempotency_key=?"), any(Object[].class))).thenReturn(List.of(done));

        Map<String, Object> result = service.redeemChoice("choice-1", "000008",
                new com.somtop.modules.gift.api.dto.GiftDtos.ChoiceRedemption(List.of("徽章")));

        assertEquals(done, result);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void sixDigitCodeKeepsLeadingZeroes() {
        assertEquals("GIFT-000008", GiftCodes.normalize("000008"));
        assertEquals("GIFT-000008", GiftCodes.normalize("gift-000008"));
    }
}
