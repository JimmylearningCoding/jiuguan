package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattlePlayerView;
import com.somtop.modules.battle.domain.BattleTableEntity;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.domain.MembershipView;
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

class MttSettlementTest {
    private final BattleMapper battles = mock(BattleMapper.class);
    private final BattleTableMapper tables = mock(BattleTableMapper.class);
    private final BattlePlayerMapper players = mock(BattlePlayerMapper.class);
    private final MembershipMapper memberships = mock(MembershipMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final BattleService service = new BattleService(battles, tables, players,
            mock(BattleActionMapper.class), mock(WorkLogMapper.class), mock(TemplateMapper.class),
            mock(RoomMapper.class), mock(PlayerMapper.class), mock(AssetService.class), memberships,
            new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class),
            mock(BattleTableAssignmentService.class), jdbc);

    @BeforeEach void setup() {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "dealer", 2L));
        BattleEntity battle = new BattleEntity(); battle.id = 17L; battle.tenantId = 1L; battle.storeId = 11L;
        battle.createdBy = 2L; battle.status = 2;
        battle.snapshotJson = "{\"config\":{\"tableMode\":\"multi\",\"rewardsByRank\":[" +
                "{\"rank\":1,\"score\":10},{\"rank\":2,\"score\":5}]}}";
        when(battles.findOne(17L, 1L, 11L)).thenReturn(battle);
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 2L)).thenReturn(List.of(manager));
        BattleTableEntity one = new BattleTableEntity(); one.id = 101L;
        BattleTableEntity two = new BattleTableEntity(); two.id = 102L;
        when(tables.listByBattle(1L, 11L, 17L)).thenReturn(List.of(one, two));
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM bt_mtt_move_plan"), eq(Integer.class),
                eq(1L), eq(11L), eq(17L))).thenReturn(0);
        when(players.listByBattle(1L, 11L, 17L)).thenReturn(List.of(
                player(1L, "W", 1), player(2L, "D2", 2), player(3L, "D3", 2)));
        when(jdbc.queryForList(startsWith("SELECT id,player_id,action_type FROM bt_battle_action"),
                eq(1L), eq(11L), eq(17L))).thenReturn(List.of(
                Map.of("id", 30L, "player_id", 2L, "action_type", "DROP"),
                Map.of("id", 20L, "player_id", 3L, "action_type", "DROP"),
                Map.of("id", 12L, "player_id", 3L, "action_type", "JOIN"),
                Map.of("id", 11L, "player_id", 2L, "action_type", "JOIN"),
                Map.of("id", 10L, "player_id", 1L, "action_type", "JOIN")));
    }

    private BattlePlayerView player(Long id, String sid, int status) {
        BattlePlayerView p = new BattlePlayerView(); p.playerId = id; p.sid = sid; p.name = sid; p.status = status;
        return p;
    }

    @AfterEach void clear() { TenantContext.clear(); }

    @Test void ranksAcrossTablesByReverseDropOrder() {
        var preview = service.previewMttSettlement(17L);
        assertEquals(List.of("W", "D2", "D3"), preview.players().stream().map(x -> x.sid()).toList());
        assertEquals(List.of(1, 2, 3), preview.players().stream().map(x -> x.rank()).toList());
        assertEquals(List.of(10, 5, 0), preview.players().stream().map(x -> x.score()).toList());
    }

    @Test void refusesSettlementWhileAnyMoveIsPending() {
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM bt_mtt_move_plan"), eq(Integer.class),
                eq(1L), eq(11L), eq(17L))).thenReturn(1);
        assertThrows(BusinessException.class, () -> service.previewMttSettlement(17L));
    }
}
