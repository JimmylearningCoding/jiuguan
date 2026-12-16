package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.domain.*;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SingleTableSettlementTest {
    private BattleService service;
    private BattleEntity battle;
    private BattleMapper battles;
    private BattlePlayerMapper players;
    private JdbcTemplate jdbc;
    private BattleTableMapper tables;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "dealer", 2L));
        battles = mock(BattleMapper.class);
        tables = mock(BattleTableMapper.class);
        players = mock(BattlePlayerMapper.class);
        jdbc = mock(JdbcTemplate.class);
        service = new BattleService(battles, tables, players, mock(BattleActionMapper.class),
                mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class),
                mock(PlayerMapper.class), mock(AssetService.class), mock(MembershipMapper.class),
                new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class),
                mock(BattleTableAssignmentService.class), jdbc);
        battle = new BattleEntity(); battle.id = 88L; battle.tenantId = 1L; battle.storeId = 11L;
        battle.status = 2;
        battle.snapshotJson = "{\"config\":{\"rewardsByRank\":[{\"rank\":1,\"score\":10},{\"rank\":2,\"score\":5},{\"rank\":3,\"score\":1}]}}";
        when(battles.findOne(88L, 1L, 11L)).thenReturn(battle);
        BattleTableEntity table = new BattleTableEntity(); table.id = 7L;
        when(tables.listByBattle(1L, 11L, 88L)).thenReturn(List.of(table));
        when(players.listByBattle(1L, 11L, 88L)).thenReturn(List.of(player(101L,"A",2), player(102L,"B",1), player(103L,"C",2)));
        when(jdbc.queryForList(contains("FROM bt_battle_action"), eq(1L), eq(11L), eq(88L))).thenReturn(List.of(
                Map.of("id", 30L, "player_id", 101L, "action_type", "DROP"),
                Map.of("id", 20L, "player_id", 103L, "action_type", "DROP"),
                Map.of("id", 10L, "player_id", 103L, "action_type", "JOIN"),
                Map.of("id", 9L, "player_id", 102L, "action_type", "JOIN"),
                Map.of("id", 8L, "player_id", 101L, "action_type", "JOIN")));
    }

    private BattlePlayerView player(long id, String sid, int status) {
        BattlePlayerView p = new BattlePlayerView(); p.playerId = id; p.sid = sid; p.name = sid; p.status = status;
        return p;
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void survivorWinsAndDropsAreRankedInReverseOrderWithTemplatePoints() {
        var ranking = service.previewSingleTableSettlement(88L).players();
        assertEquals(List.of("B", "A", "C"), ranking.stream().map(r -> r.sid()).toList());
        assertEquals(List.of(1, 2, 3), ranking.stream().map(r -> r.rank()).toList());
        assertEquals(List.of(10, 5, 1), ranking.stream().map(r -> r.score()).toList());
    }

    @Test void refusesStartWithFewerThanTwoSeatedPlayers() {
        BattleEntity opening = new BattleEntity(); opening.id = 88L; opening.tenantId = 1L; opening.storeId = 11L;
        opening.status = 1;
        when(battles.lock(88L, 1L, 11L)).thenReturn(opening);
        when(players.countPendingCard(1L, 11L, 88L)).thenReturn(0);
        when(players.countSeated(1L, 11L, 88L)).thenReturn(1);
        BusinessException error = assertThrows(BusinessException.class, () -> service.start(88L));
        assertEquals("至少 2 人落座才能开局", error.getMessage());
        verify(battles, never()).updateById(any(BattleEntity.class));
    }

    @Test void refusesStartWhenOrangePendingPlayersExist() {
        BattleEntity opening = new BattleEntity(); opening.id = 88L; opening.tenantId = 1L; opening.storeId = 11L;
        opening.status = 1;
        when(battles.lock(88L, 1L, 11L)).thenReturn(opening);
        when(players.countPendingCard(1L, 11L, 88L)).thenReturn(2);
        BusinessException error = assertThrows(BusinessException.class, () -> service.start(88L));
        assertEquals("仍有 2 名橙色就绪玩家未消耗游戏卡，需完成游戏卡报名后才能开局", error.getMessage());
        verify(battles, never()).updateById(any(BattleEntity.class));
    }

    @Test void refusesReplacementAndUnaccountedPlayers() {
        when(jdbc.queryForList(contains("FROM bt_battle_action"), eq(1L), eq(11L), eq(88L))).thenReturn(List.of(
                Map.of("id", 30L, "player_id", 101L, "action_type", "JOIN"),
                Map.of("id", 20L, "player_id", 101L, "action_type", "DROP"),
                Map.of("id", 10L, "player_id", 103L, "action_type", "DROP")));
        assertThrows(BusinessException.class, () -> service.previewSingleTableSettlement(88L));
        when(players.listByBattle(1L, 11L, 88L)).thenReturn(List.of(player(101L,"A",2), player(102L,"B",1), player(103L,"C",5)));
        assertThrows(BusinessException.class, () -> service.previewSingleTableSettlement(88L));
    }
}
