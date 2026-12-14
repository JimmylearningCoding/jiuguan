package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.MttMovePlanRequest;
import com.somtop.modules.battle.api.dto.BattleDtos.MttMoveTarget;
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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MttMovePlanTest {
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
        TenantContext.set(new TenantInfo(1L, 11L, 3L, "dealer", 3L));
        BattleEntity battle = new BattleEntity();
        battle.id = 17L; battle.tenantId = 1L; battle.storeId = 11L; battle.createdBy = 3L;
        battle.status = 2; battle.snapshotJson = "{\"config\":{\"tableMode\":\"multi\"}}";
        when(battles.lock(17L, 1L, 11L)).thenReturn(battle);
        when(battles.findOne(17L, 1L, 11L)).thenReturn(battle);
        BattleTableEntity source = table(101L, "1号桌", 9);
        BattleTableEntity target = table(102L, "2号桌", 2);
        when(tables.listByBattle(1L, 11L, 17L)).thenReturn(List.of(source, target));
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 3L)).thenReturn(List.of(manager));
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM bt_mtt_move_plan"), eq(Integer.class),
                eq(1L), eq(11L), eq(17L))).thenReturn(0);
        when(players.listByBattle(1L, 11L, 17L)).thenReturn(List.of(
                player(21L, 101L, 1), player(22L, 101L, 2), player(23L, 102L, 1)));
    }

    private BattleTableEntity table(Long id, String name, int seats) {
        BattleTableEntity t = new BattleTableEntity(); t.id = id; t.tableName = name; t.seatCount = seats; return t;
    }

    private BattlePlayerView player(Long id, Long tableId, int seat) {
        BattlePlayerView p = new BattlePlayerView(); p.playerId = id; p.tableId = tableId; p.seatNo = seat; p.status = 1; return p;
    }

    @AfterEach void clear() { TenantContext.clear(); }

    @Test void rejectsPlanWhenTargetCapacityWouldBeExceeded() {
        assertThrows(BusinessException.class, () -> service.createMovePlan(17L,
                new MttMovePlanRequest(101L, List.of(new MttMoveTarget(21L, 102L),
                        new MttMoveTarget(22L, 102L)))));
        verify(jdbc, never()).update(startsWith("INSERT INTO bt_mtt_move_plan"), any(Object[].class));
    }

    @Test void onlyCreatingManagerMayPlanMoves() {
        TenantContext.set(new TenantInfo(1L, 11L, 4L, "dealer", 4L));
        assertThrows(BusinessException.class, () -> service.createMovePlan(17L,
                new MttMovePlanRequest(101L, List.of(new MttMoveTarget(21L, 102L),
                        new MttMoveTarget(22L, 102L)))));
    }

    @Test void createsTableOnlyPlanForEverySourcePlayer() {
        when(players.listByBattle(1L, 11L, 17L)).thenReturn(List.of(
                player(21L, 101L, 1), player(23L, 102L, 1)));
        service.createMovePlan(17L,
                new MttMovePlanRequest(101L, List.of(new MttMoveTarget(21L, 102L))));
        verify(jdbc).update(startsWith("INSERT INTO bt_mtt_move_plan"),
                eq(1L), eq(11L), eq(17L), eq(21L), eq(101L), eq(1), eq(102L));
    }

    @Test void fourFourFourCanBePlannedAsSixSix() {
        BattleTableEntity first = table(101L, "1号桌", 9);
        BattleTableEntity second = table(102L, "2号桌", 9);
        BattleTableEntity source = table(103L, "3号桌", 9);
        when(tables.listByBattle(1L, 11L, 17L)).thenReturn(List.of(first, second, source));
        when(players.listByBattle(1L, 11L, 17L)).thenReturn(List.of(
                player(1L, 101L, 1), player(2L, 101L, 2), player(3L, 101L, 3), player(4L, 101L, 4),
                player(5L, 102L, 1), player(6L, 102L, 2), player(7L, 102L, 3), player(8L, 102L, 4),
                player(9L, 103L, 1), player(10L, 103L, 2), player(11L, 103L, 3), player(12L, 103L, 4)));
        service.createMovePlan(17L, new MttMovePlanRequest(103L, List.of(
                new MttMoveTarget(9L, 101L), new MttMoveTarget(10L, 101L),
                new MttMoveTarget(11L, 102L), new MttMoveTarget(12L, 102L))));
        verify(jdbc, times(4)).update(startsWith("INSERT INTO bt_mtt_move_plan"), any(Object[].class));
    }
}
