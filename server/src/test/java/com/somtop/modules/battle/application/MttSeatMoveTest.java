package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.SeatRequest;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattlePlayerEntity;
import com.somtop.modules.battle.domain.BattleTableEntity;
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

class MttSeatMoveTest {
    private final BattleMapper battles = mock(BattleMapper.class);
    private final BattleTableMapper tables = mock(BattleTableMapper.class);
    private final BattlePlayerMapper players = mock(BattlePlayerMapper.class);
    private final BattleActionMapper actions = mock(BattleActionMapper.class);
    private final PlayerMapper directory = mock(PlayerMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AssetService assets = mock(AssetService.class);
    private final BattleService service = new BattleService(battles, tables, players, actions,
            mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class), directory,
            assets, mock(MembershipMapper.class), new ObjectMapper(), mock(AuditService.class),
            mock(RankRewardService.class), mock(BattleTableAssignmentService.class), jdbc);
    private final BattlePlayerEntity seated = new BattlePlayerEntity();

    @BeforeEach void setup() {
        TenantContext.set(new TenantInfo(1L, 11L, 99L, "customer", 99L));
        BattleEntity battle = new BattleEntity();
        battle.id = 17L; battle.tenantId = 1L; battle.storeId = 11L; battle.status = 2;
        battle.snapshotJson = "{\"config\":{\"tableMode\":\"multi\"}}";
        when(battles.lock(17L, 1L, 11L)).thenReturn(battle);
        PlayerEntity player = new PlayerEntity(); player.id = 42L;
        when(directory.findByCustomer(1L, 11L, 99L)).thenReturn(player);
        seated.id = 10L; seated.playerId = 42L; seated.tableId = 101L; seated.seatNo = 3; seated.status = 1;
        when(players.lock(1L, 11L, 17L, 42L)).thenReturn(seated);
        BattleTableEntity target = new BattleTableEntity();
        target.id = 102L; target.roomId = 2L; target.seatCount = 9;
        when(tables.lockOne(102L, 1L, 11L, 17L)).thenReturn(target);
    }

    @AfterEach void clear() { TenantContext.clear(); }

    @Test void plannedPlayerMovesByScanningEmptySeatWithoutNewPayment() {
        when(jdbc.queryForList(startsWith("SELECT id,from_table_id"), eq(1L), eq(11L), eq(17L), eq(42L)))
                .thenReturn(List.of(Map.of("id", 5L, "from_table_id", 101L, "from_seat_no", 3,
                        "to_table_id", 102L, "status", "PENDING")));
        service.reserveCustomerSeat(17L, new SeatRequest(102L, 6), 2L);
        assertEquals(102L, seated.tableId);
        assertEquals(6, seated.seatNo);
        assertEquals(1, seated.status);
        verify(jdbc).update(startsWith("UPDATE bt_mtt_move_plan"), eq(5L));
        verify(players).updateById(seated);
        verifyNoInteractions(assets);
    }

    @Test void rejectsScanWithoutPlanAndKeepsOriginalSeat() {
        when(jdbc.queryForList(startsWith("SELECT id,from_table_id"), eq(1L), eq(11L), eq(17L), eq(42L)))
                .thenReturn(List.of());
        assertThrows(BusinessException.class, () -> service.reserveCustomerSeat(17L, new SeatRequest(102L, 6), 2L));
        assertEquals(101L, seated.tableId);
        assertEquals(3, seated.seatNo);
        verify(players, never()).updateById(any(BattlePlayerEntity.class));
    }

    @Test void occupiedTargetKeepsOriginalSeat() {
        when(jdbc.queryForList(startsWith("SELECT id,from_table_id"), eq(1L), eq(11L), eq(17L), eq(42L)))
                .thenReturn(List.of(Map.of("id", 5L, "from_table_id", 101L, "from_seat_no", 3,
                        "to_table_id", 102L, "status", "PENDING")));
        when(players.lockOccupiedSeat(1L, 11L, 17L, 102L, 6)).thenReturn(List.of(999L));
        assertThrows(BusinessException.class, () -> service.reserveCustomerSeat(17L, new SeatRequest(102L, 6), 2L));
        assertEquals(101L, seated.tableId);
        verify(players, never()).updateById(any(BattlePlayerEntity.class));
    }
}
