package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleSeatReservationTest {
    private final BattleMapper battles = mock(BattleMapper.class);
    private final BattleTableMapper tables = mock(BattleTableMapper.class);
    private final BattlePlayerMapper players = mock(BattlePlayerMapper.class);
    private final PlayerMapper playerDirectory = mock(PlayerMapper.class);
    private final AssetService assets = mock(AssetService.class);
    private final BattleService service = new BattleService(battles, tables, players,
            mock(BattleActionMapper.class), mock(WorkLogMapper.class), mock(TemplateMapper.class),
            mock(RoomMapper.class), playerDirectory, assets, mock(MembershipMapper.class),
            new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES), mock(AuditService.class), mock(RankRewardService.class),
            mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));

    @BeforeEach void setup() {
        TenantContext.set(new TenantInfo(8L, 9L, 10L, "customer", 10L));
        BattleEntity battle = new BattleEntity();
        battle.id = 88L; battle.tenantId = 8L; battle.storeId = 9L; battle.status = 1;
        battle.snapshotJson = "{\"config\":{\"gameCard\":{\"itemId\":77,\"entryQty\":2},\"chipConfig\":{\"initial\":20000}}}";
        when(battles.lock(88L, 8L, 9L)).thenReturn(battle);
        when(battles.findOne(88L, 8L, 9L)).thenReturn(battle);
        PlayerEntity player = new PlayerEntity(); player.id = 11L; player.sid = "SID11";
        when(playerDirectory.findByCustomer(8L, 9L, 10L)).thenReturn(player);
        BattleTableEntity table = new BattleTableEntity();
        table.id = 22L; table.roomId = 33L; table.seatCount = 6;
        when(tables.lockOne(22L, 8L, 9L, 88L)).thenReturn(table);
        when(tables.listByBattle(8L, 9L, 88L)).thenReturn(List.of(table));
        when(players.lockOccupiedSeat(8L, 9L, 88L, 22L, 4)).thenReturn(List.of());
    }

    @AfterEach void clear() { TenantContext.clear(); }

    @Test void reservesAnyValidRoomSeatWithoutChargingCard() {
        service.reserveCustomerSeat(88L, new SeatRequest(22L, 4), 33L);
        var captured = org.mockito.ArgumentCaptor.forClass(BattlePlayerEntity.class);
        verify(players).insert(captured.capture());
        BattlePlayerEntity pending = captured.getValue();
        assertEquals(5, pending.status);
        assertEquals("UNPAID", pending.ticketStatus);
        assertEquals(22L, pending.tableId);
        assertEquals(4, pending.seatNo);
        assertEquals(0L, pending.chips);
        verifyNoInteractions(assets);
    }

    @Test void repeatScanOfOwnPendingSeatDoesNotInsertAgain() {
        BattlePlayerEntity pending = new BattlePlayerEntity();
        pending.status = 5; pending.tableId = 22L; pending.seatNo = 4;
        pending.seatedAt = java.time.LocalDateTime.now();
        when(players.lock(8L, 9L, 88L, 11L)).thenReturn(pending);
        service.reserveCustomerSeat(88L, new SeatRequest(22L, 4), 33L);
        verify(players, never()).insert(any(BattlePlayerEntity.class));
        verifyNoInteractions(assets);
    }

    @Test void expiredPendingSeatCannotConsumeCardAndCanBeReservedAgainAfterRelease() {
        BattlePlayerEntity pending = new BattlePlayerEntity();
        pending.status = 5; pending.tableId = 22L; pending.seatNo = 4; pending.playerId = 11L;
        pending.seatedAt = java.time.LocalDateTime.now().minusMinutes(6);
        when(players.lock(8L, 9L, 88L, 11L)).thenReturn(pending);
        assertThrows(BusinessException.class, () -> service.joinCustomer(88L));
        verifyNoInteractions(assets);
        pending.status = 4; pending.tableId = null; pending.seatNo = null;
        service.reserveCustomerSeat(88L, new SeatRequest(22L, 4), 33L);
        assertEquals(5, pending.status);
        assertEquals(22L, pending.tableId);
        assertEquals(4, pending.seatNo);
        verify(players).updateById(pending);
        verify(players, never()).insert(any(BattlePlayerEntity.class));
    }

    @Test void dealerCanCancelOnlyPendingSeatAndFreeItsPlace() {
        PlayerEntity player = new PlayerEntity(); player.id = 11L; player.sid = "SID11";
        when(playerDirectory.findEntityBySid(8L, 9L, "SID11")).thenReturn(player);
        BattlePlayerEntity pending = new BattlePlayerEntity();
        pending.playerId = 11L; pending.status = 5; pending.tableId = 22L; pending.seatNo = 4;
        when(players.lock(8L, 9L, 88L, 11L)).thenReturn(pending);
        when(players.cancelPendingSeatByDealer(8L, 9L, 88L, 11L)).thenReturn(1);
        service.cancelPendingSeat(88L, "SID11", 22L, "cancel-hold");
        verify(players).cancelPendingSeatByDealer(8L, 9L, 88L, 11L);
        pending.status = 1;
        assertThrows(BusinessException.class, () -> service.cancelPendingSeat(88L, "SID11", 22L, "another-key"));
    }

    @Test void wrongRoomAndOccupiedSeatCannotBeReserved() {
        assertThrows(BusinessException.class, () -> service.reserveCustomerSeat(88L, new SeatRequest(22L, 4), 99L));
        when(players.lockOccupiedSeat(8L, 9L, 88L, 22L, 4)).thenReturn(List.of(99L));
        assertThrows(BusinessException.class, () -> service.reserveCustomerSeat(88L, new SeatRequest(22L, 4), 33L));
        verify(players, never()).insert(any(BattlePlayerEntity.class));
    }

    @Test void payingCardCompletesTheSameReservedSeat() {
        BattlePlayerEntity pending = new BattlePlayerEntity();
        pending.status = 5; pending.tableId = 22L; pending.seatNo = 4; pending.playerId = 11L;
        when(players.lock(8L, 9L, 88L, 11L)).thenReturn(pending);
        service.joinCustomer(88L);
        assertEquals(1, pending.status);
        assertEquals("PAID", pending.ticketStatus);
        assertEquals(22L, pending.tableId);
        assertEquals(4, pending.seatNo);
        verify(assets).consumeItemForBiz(eq(8L), eq(9L), eq(11L), eq(77L), eq(2L),
                eq("BATTLE_JOIN"), eq("BATTLE-88"), anyString(), anyString());
        verify(players).updateById(pending);
        verify(players, never()).insert(any(BattlePlayerEntity.class));
    }
}
