package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.RankInput;
import com.somtop.modules.battle.api.dto.BattleDtos.SettlementRequest;
import com.somtop.modules.battle.domain.*;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleSettlementRewardTest {
    private BattleMapper battles;
    private BattlePlayerMapper entrants;
    private BattleActionMapper actions;
    private PlayerMapper players;
    private AssetService assets;
    private JdbcTemplate jdbc;
    private BattleService service;
    private BattleEntity battle;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "dealer", 2L));
        battles = mock(BattleMapper.class);
        BattleTableMapper tables = mock(BattleTableMapper.class);
        entrants = mock(BattlePlayerMapper.class);
        actions = mock(BattleActionMapper.class);
        players = mock(PlayerMapper.class);
        assets = mock(AssetService.class);
        jdbc = mock(JdbcTemplate.class);
        TemplateMapper templates = mock(TemplateMapper.class);
        service = new BattleService(battles, tables, entrants, actions, mock(WorkLogMapper.class), templates,
                mock(RoomMapper.class), players, assets, mock(MembershipMapper.class), new ObjectMapper(),
                mock(AuditService.class), mock(RankRewardService.class), mock(BattleTableAssignmentService.class), jdbc);
        battle = new BattleEntity(); battle.id = 88L; battle.tenantId = 1L; battle.storeId = 11L;
        battle.templateId = 7L; battle.status = 2;
        battle.snapshotJson = "{\"config\":{\"rankRewards\":[" +
                "{\"rank\":1,\"itemId\":1006,\"qty\":2,\"expireDays\":30}," +
                "{\"rank\":1,\"itemId\":1003,\"qty\":1000,\"expireDays\":0}," +
                "{\"rank\":2,\"itemId\":1006,\"qty\":1,\"expireDays\":0}]}}";
        when(battles.lock(88L, 1L, 11L)).thenReturn(battle);
        when(battles.findOne(88L, 1L, 11L)).thenReturn(battle);
        when(tables.listByBattle(1L, 11L, 88L)).thenReturn(List.of());
        when(entrants.listByBattle(1L, 11L, 88L)).thenReturn(List.of());
        BattleTemplateEntity template = new BattleTemplateEntity(); template.id = 7L; template.name = "奖励测试";
        when(templates.findOne(7L, 1L, 11L)).thenReturn(template);
        player("A", 301L); player("B", 302L);
    }

    private void player(String sid, long id) {
        PlayerEntity p = new PlayerEntity(); p.id = id; p.sid = sid;
        when(players.findEntityBySid(1L, 11L, sid)).thenReturn(p);
        BattlePlayerEntity bp = new BattlePlayerEntity(); bp.playerId = id; bp.battleId = 88L; bp.status = 1;
        when(entrants.lock(1L, 11L, 88L, id)).thenReturn(bp);
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void grantsEveryConfiguredAssetWithDistinctIdempotencyKeys() {
        service.settle(88L, new SettlementRequest(List.of(
                new RankInput("A", 1, 10), new RankInput("B", 2, 5))), "settle-reward-once");

        verify(assets).grantItemForBiz(1L, 11L, 301L, 1006L, 2L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:0", "比赛第 1 名奖励", 30);
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1003L, 1000L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:1", "比赛第 1 名奖励", 0);
        verify(assets).grantItemForBiz(1L, 11L, 302L, 1006L, 1L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:302:2:2", "比赛第 2 名奖励", 0);
        assertEquals(3, battle.status);
    }

    @Test void manualSettlementAlsoCreditsSeasonPoints() {
        when(jdbc.queryForList(contains("FROM rk_season"), eq(Long.class), eq(1L), eq(11L))).thenReturn(List.of(1L));
        service.settle(88L, new SettlementRequest(List.of(new RankInput("A", 1, 10), new RankInput("B", 2, 5))), "manual-points");
        verify(jdbc).update(contains("INSERT INTO as_points_account"), eq(1L), eq(11L), eq(301L), eq(1L), eq(10));
        verify(jdbc).update(contains("INSERT INTO as_points_account"), eq(1L), eq(11L), eq(302L), eq(1L), eq(5));
        verify(jdbc).update(contains("INSERT INTO rk_score_log"), eq(1L), eq(11L), eq(301L), eq(1L), eq("RANK"), eq(10), eq("BATTLE-88"));
    }

    @Test void sameSettlementReplayDoesNotGrantAgainAndChangedListConflicts() {
        BattleActionEntity previous = new BattleActionEntity(); previous.tenantId = 1L; previous.storeId = 11L;
        previous.battleId = 88L; previous.actionType = "SETTLE";
        previous.payloadJson = "{\"fingerprint\":\"[{\\\"sid\\\":\\\"A\\\",\\\"rank\\\":1,\\\"score\\\":10},{\\\"sid\\\":\\\"B\\\",\\\"rank\\\":2,\\\"score\\\":5}]\"}";
        when(actions.findByIdem("same-settlement")).thenReturn(previous);
        SettlementRequest same = new SettlementRequest(List.of(new RankInput("A", 1, 10), new RankInput("B", 2, 5)));
        service.settle(88L, same, "same-settlement");
        verify(assets, never()).grantItemForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(),
                anyString(), anyString(), anyString(), anyString(), any());
        assertThrows(BusinessException.class, () -> service.settle(88L,
                new SettlementRequest(List.of(new RankInput("B", 1, 5))), "same-settlement"));
    }

    @Test void wrongPlayerDuplicatePlayerDuplicateRankAndInvalidRankCannotGrant() {
        assertThrows(BusinessException.class, () -> service.settle(88L, new SettlementRequest(List.of(
                new RankInput("A", 1, 0), new RankInput("UNKNOWN", 2, 0))), "wrong-player"));
        assertThrows(BusinessException.class, () -> service.settle(88L, new SettlementRequest(List.of(
                new RankInput("A", 1, 0), new RankInput("A", 2, 0))), "duplicate-player"));
        assertThrows(BusinessException.class, () -> service.settle(88L, new SettlementRequest(List.of(
                new RankInput("A", 1, 0), new RankInput("B", 1, 0))), "duplicate-rank"));
        assertThrows(BusinessException.class, () -> service.settle(88L, new SettlementRequest(List.of(
                new RankInput("A", 0, 0))), "invalid-rank"));
        verify(entrants, never()).updateById(any(BattlePlayerEntity.class));
        verify(assets, never()).grantItemForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(),
                anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test void newRewardsByRankFormatWorksWithoutLegacyMirror() {
        battle.snapshotJson = "{\"config\":{\"rewardsByRank\":[{\"rank\":1,\"items\":[" +
                "{\"itemId\":1006,\"count\":3,\"expireDays\":7}," +
                "{\"itemId\":1003,\"count\":2000,\"expireDays\":0}]}]}}";
        service.settle(88L, new SettlementRequest(List.of(new RankInput("A", 1, 0))), "new-format-reward");
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1006L, 3L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:0", "比赛第 1 名奖励", 7);
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1003L, 2000L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:1", "比赛第 1 名奖励", 0);
    }

    @Test void canonicalRewardsByRankWinsOverStaleLegacyMirror() {
        battle.snapshotJson = "{\"config\":{" +
                "\"rankRewards\":[{\"rank\":1,\"itemId\":1006,\"qty\":9,\"expireDays\":0}]," +
                "\"rewardsByRank\":[{\"rank\":1,\"items\":[" +
                "{\"itemId\":1006,\"count\":3,\"expireDays\":7}," +
                "{\"itemId\":1201,\"count\":2,\"expireDays\":0}]}]}}";
        service.settle(88L, new SettlementRequest(List.of(new RankInput("A", 1, 0))), "canonical-reward-priority");
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1006L, 3L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:0", "比赛第 1 名奖励", 7);
        verify(assets).grantItemForBiz(1L, 11L, 301L, 1201L, 2L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:1", "比赛第 1 名奖励", 0);
        verify(assets, never()).grantItemForBiz(1L, 11L, 301L, 1006L, 9L, "BATTLE_REWARD", "BATTLE-88",
                "battle:88:reward:301:1:0", "比赛第 1 名奖励", 0);
    }
}
