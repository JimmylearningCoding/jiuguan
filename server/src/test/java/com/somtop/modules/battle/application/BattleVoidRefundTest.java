package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.VoidRequest;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleVoidRefundTest {
    private BattleService service;
    private BattleEntity battle;
    private BattleMapper battles;
    private AssetService assets;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "dealer", 2L));
        battles = mock(BattleMapper.class);
        assets = mock(AssetService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        battle = new BattleEntity(); battle.id = 88L; battle.tenantId = 1L; battle.storeId = 11L;
        battle.status = 2; battle.snapshotJson = "{}";
        when(battles.lock(88L, 1L, 11L)).thenReturn(battle);
        when(battles.findOne(88L, 1L, 11L)).thenReturn(battle);
        when(jdbc.queryForList(contains("FROM as_item_log"), eq(1L), eq(11L), eq("BATTLE-88")))
                .thenReturn(List.of(Map.of("id", 7L, "playerId", 301L, "itemId", 1201L, "changeQty", -1L)));
        service = new BattleService(battles, mock(BattleTableMapper.class), mock(BattlePlayerMapper.class),
                mock(BattleActionMapper.class), mock(WorkLogMapper.class), mock(TemplateMapper.class),
                mock(RoomMapper.class), mock(PlayerMapper.class), assets, mock(MembershipMapper.class),
                new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class),
                mock(BattleTableAssignmentService.class), jdbc);
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void voidReturnsConsumedGameCardsWithAnIdempotentBusinessLog() {
        service.voidBattle(88L, new VoidRequest("single player", true), "void-refund");
        assertEquals(4, battle.status);
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1201L, 1L, "BATTLE_REFUND",
                "BATTLE-88", "battle:88:void-refund:7", "比赛作废退回游戏卡", null);
    }
}
