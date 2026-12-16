package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattlePlayerEntity;
import com.somtop.modules.battle.domain.BattlePlayerView;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleStartPendingPlayersTest {
    private final BattleMapper battles = mock(BattleMapper.class);
    private final BattleTableMapper tables = mock(BattleTableMapper.class);
    private final BattlePlayerMapper players = mock(BattlePlayerMapper.class);
    private final AssetService assets = mock(AssetService.class);
    private final AuditService audit = mock(AuditService.class);
    private BattleService service;
    private BattleEntity battle;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "dealer", 2L));
        service = new BattleService(battles, tables, players, mock(BattleActionMapper.class),
                mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class),
                mock(PlayerMapper.class), assets, mock(MembershipMapper.class),
                new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES), audit, mock(RankRewardService.class),
                mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));
        battle = new BattleEntity();
        battle.id = 88L; battle.tenantId = 1L; battle.storeId = 11L; battle.status = 1;
        battle.snapshotJson = "{\"config\":{\"gameCard\":{\"itemId\":77,\"entryQty\":2},\"chipConfig\":{\"initial\":20000}}}";
        when(battles.lock(88L, 1L, 11L)).thenReturn(battle);
        when(battles.findOne(88L, 1L, 11L)).thenReturn(battle);
        when(tables.listByBattle(1L, 11L, 88L)).thenReturn(List.of());
        when(players.listByBattle(1L, 11L, 88L)).thenReturn(List.of());
        when(players.countSeated(1L, 11L, 88L)).thenReturn(2);
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    private BattlePlayerView pendingView(long playerId, String name, LocalDateTime seatedAt) {
        BattlePlayerView p = new BattlePlayerView();
        p.id = playerId + 100; p.playerId = playerId; p.sid = "S" + playerId; p.name = name;
        p.status = 5; p.ticketStatus = "UNPAID"; p.tableId = 22L; p.seatNo = 4;
        p.seatedAt = seatedAt;
        return p;
    }

    private BattlePlayerEntity pendingEntity(long playerId) {
        BattlePlayerEntity p = new BattlePlayerEntity();
        p.id = playerId + 100; p.playerId = playerId; p.battleId = 88L;
        p.status = 5; p.ticketStatus = "UNPAID"; p.chips = 0L;
        p.seatedAt = LocalDateTime.now();
        return p;
    }

    @Test void startsWithTwoGreenAndTwoOrangePendingPlayersAndSettlesCards() {
        BattlePlayerView a = pendingView(11L, "待付甲", LocalDateTime.now());
        BattlePlayerView b = pendingView(12L, "待付乙", LocalDateTime.now());
        BattlePlayerEntity pa = pendingEntity(11L);
        BattlePlayerEntity pb = pendingEntity(12L);
        when(players.lockPendingPlayers(1L, 11L, 88L)).thenReturn(List.of(a, b));
        when(players.lock(1L, 11L, 88L, 11L)).thenReturn(pa);
        when(players.lock(1L, 11L, 88L, 12L)).thenReturn(pb);

        service.start(88L);

        assertEquals(2, battle.status);
        assertEquals(1, pa.status); assertEquals("PAID", pa.ticketStatus); assertEquals(20000L, pa.chips);
        assertEquals(1, pb.status); assertEquals("PAID", pb.ticketStatus); assertEquals(20000L, pb.chips);
        verify(assets).consumeItemForBiz(eq(1L), eq(11L), eq(11L), eq(77L), eq(2L),
                eq("BATTLE_JOIN"), eq("BATTLE-88"), eq("battle:88:join:11"), contains("比赛开局自动确认报名扣游戏卡"));
        verify(assets).consumeItemForBiz(eq(1L), eq(11L), eq(12L), eq(77L), eq(2L),
                eq("BATTLE_JOIN"), eq("BATTLE-88"), eq("battle:88:join:12"), contains("比赛开局自动确认报名扣游戏卡"));
        verify(players).updateById(pa);
        verify(players).updateById(pb);
        verify(battles).updateById(battle);
    }

    @Test void refusesStartWhenPendingPlayerLacksGameCards() {
        BattlePlayerView a = pendingView(11L, "待付甲", LocalDateTime.now());
        BattlePlayerEntity pa = pendingEntity(11L);
        when(players.lockPendingPlayers(1L, 11L, 88L)).thenReturn(List.of(a));
        when(players.lock(1L, 11L, 88L, 11L)).thenReturn(pa);
        doThrow(new BusinessException(ErrorCode.BUSINESS_ERROR, "券卡余额不足"))
                .when(assets).consumeItemForBiz(eq(1L), eq(11L), eq(11L), eq(77L), eq(2L),
                        eq("BATTLE_JOIN"), eq("BATTLE-88"), eq("battle:88:join:11"), anyString());

        BusinessException error = assertThrows(BusinessException.class, () -> service.start(88L));

        assertTrue(error.getMessage().contains("待付甲"));
        assertTrue(error.getMessage().contains("券卡余额不足"));
        assertEquals(5, pa.status);
        verify(battles, never()).updateById(any(BattleEntity.class));
    }

    @Test void refusesStartWhenPendingSeatExpiredWithoutCharging() {
        BattlePlayerView a = pendingView(11L, "待付甲", LocalDateTime.now().minusMinutes(6));
        when(players.lockPendingPlayers(1L, 11L, 88L)).thenReturn(List.of(a));

        BusinessException error = assertThrows(BusinessException.class, () -> service.start(88L));

        assertTrue(error.getMessage().contains("占座已超时"));
        verifyNoInteractions(assets);
        verify(battles, never()).updateById(any(BattleEntity.class));
    }
}
