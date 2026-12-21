package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos;
import com.somtop.modules.battle.domain.*;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleLiveEventTest {
    private BattleMapper battles;
    private BattleTableMapper tables;
    private BattlePlayerMapper entrants;
    private BattleActionMapper actions;
    private PlayerMapper players;
    private AssetService assets;
    private JdbcTemplate jdbc;
    private BattleTableAssignmentService tableAssignments;
    private BattleService service;
    private BattleEntity battle;
    private BattlePlayerEntity entrant;

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 11L, 3L, "dealer", 3L));
        battles = mock(BattleMapper.class); tables = mock(BattleTableMapper.class);
        entrants = mock(BattlePlayerMapper.class); actions = mock(BattleActionMapper.class);
        players = mock(PlayerMapper.class); assets = mock(AssetService.class); jdbc = mock(JdbcTemplate.class);
        tableAssignments = mock(BattleTableAssignmentService.class);
        TemplateMapper templates = mock(TemplateMapper.class);
        service = new BattleService(battles, tables, entrants, actions, mock(WorkLogMapper.class), templates,
                mock(RoomMapper.class), players, assets, mock(MembershipMapper.class), new ObjectMapper(),
                mock(AuditService.class), mock(RankRewardService.class), tableAssignments, jdbc);
        battle = new BattleEntity(); battle.id = 99L; battle.tenantId = 1L; battle.storeId = 11L;
        battle.templateId = 7L; battle.status = 2; battle.startTime = LocalDateTime.now().minusMinutes(5);
        battle.snapshotJson = "{\"config\":{\"gameCard\":{\"itemId\":1006,\"entryQty\":1,\"rebuyQty\":2,\"addOnQty\":3}," +
                "\"chipConfig\":{\"initial\":10000,\"rebuyChips\":20000,\"addOnChips\":30000}," +
                "\"liveEventRules\":{\"rebuyLimit\":2,\"addOnLimit\":1,\"rebuyCutoffMinutes\":120,\"addOnCutoffMinutes\":120}}}";
        when(battles.lock(99L, 1L, 11L)).thenReturn(battle);
        when(battles.findOne(99L, 1L, 11L)).thenReturn(battle);
        BattleTemplateEntity template = new BattleTemplateEntity(); template.id = 7L; template.name = "隔离测试";
        when(templates.findOne(7L, 1L, 11L)).thenReturn(template);
        when(tables.listByBattle(1L, 11L, 99L)).thenReturn(List.of());
        when(entrants.listByBattle(1L, 11L, 99L)).thenReturn(List.of());
        PlayerEntity player = new PlayerEntity(); player.id = 301L; player.sid = "P06-TEST";
        when(players.findEntityBySid(1L, 11L, "P06-TEST")).thenReturn(player);
        entrant = new BattlePlayerEntity(); entrant.playerId = 301L; entrant.battleId = 99L;
        entrant.status = 1; entrant.tableId = 10L; entrant.seatNo = 4; entrant.chips = 0L;
        entrant.rebuyCount = 0; entrant.addOnCount = 0;
        when(entrants.lock(1L, 11L, 99L, 301L)).thenReturn(entrant);
    }

    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void rebuyConsumesSnapshotCardsAndIssuesChipsAtOriginalSeat() {
        service.rebuy(99L, "P06-TEST", 10L, null, "rebuy-once");
        verify(assets).consumeItemForBiz(1L, 11L, 301L, 1006L, 2L, "BATTLE_REBUY", "BATTLE-99",
                "battle:99:rebuy:301:1", "比赛 Rebuy 扣游戏卡");
        ArgumentCaptor<BattlePlayerEntity> saved = ArgumentCaptor.forClass(BattlePlayerEntity.class);
        verify(entrants).updateById(saved.capture());
        assertEquals(20000L, saved.getValue().chips);
        assertEquals(1, saved.getValue().rebuyCount);
        assertEquals(10L, saved.getValue().tableId);
        assertEquals(4, saved.getValue().seatNo);
        ArgumentCaptor<BattleActionEntity> action = ArgumentCaptor.forClass(BattleActionEntity.class);
        verify(actions).insert(action.capture());
        assertEquals("REBUY", action.getValue().actionType);
        assertTrue(action.getValue().payloadJson.contains("\"chipsAdded\":20000"));
        verify(assets, never()).createDebtForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
    }

    @Test void addOnAddsChipsWithoutChangingSeatOrBattlePlayerCount() {
        entrant.chips = 20000L;
        service.addOn(99L, "P06-TEST", 10L, "addon-once");
        verify(assets).consumeItemForBiz(1L, 11L, 301L, 1006L, 3L, "BATTLE_ADD_ON", "BATTLE-99",
                "battle:99:add_on:301:1", "比赛 Add-on 扣游戏卡");
        assertEquals(50000L, entrant.chips);
        assertEquals(1, entrant.addOnCount);
        assertEquals(0, entrant.rebuyCount);
        assertEquals(10L, entrant.tableId);
        assertEquals(4, entrant.seatNo);
        verify(entrants, never()).clearSeat(anyLong(), anyLong(), anyLong(), anyLong(), anyInt());
    }

    @Test void insufficientCardsCannotIssueChipsOrCreateDebt() {
        doThrow(new BusinessException(com.somtop.common.api.ErrorCode.BUSINESS_ERROR, "券卡余额不足"))
                .when(assets).consumeItemForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(),
                        anyString(), anyString(), anyString(), anyString());
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 10L, null, "not-enough"));
        verify(entrants, never()).updateById(any(BattlePlayerEntity.class));
        verify(actions, never()).insert(any(BattleActionEntity.class));
        verify(assets, never()).createDebtForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
    }

    @Test void rejectsWrongTableNonZeroChipsLimitCutoffAndSettledBattle() {
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 11L, null, "wrong-table"));
        entrant.chips = 1L;
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 10L, null, "not-zero"));
        entrant.chips = 0L; entrant.rebuyCount = 2;
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 10L, null, "over-limit"));
        entrant.rebuyCount = 0; battle.startTime = LocalDateTime.now().minusHours(3);
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 10L, null, "over-rebuy-cutoff"));
        assertThrows(BusinessException.class, () -> service.addOn(99L, "P06-TEST", 10L, "over-cutoff"));
        battle.startTime = LocalDateTime.now(); battle.status = 3;
        assertThrows(BusinessException.class, () -> service.addOn(99L, "P06-TEST", 10L, "settled"));
        verify(assets, never()).consumeItemForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(),
                anyString(), anyString(), anyString(), anyString());
    }

    @Test void replayMustMatchBattlePlayerAndActionAndNeverConsumesAgain() {
        BattleActionEntity previous = new BattleActionEntity(); previous.tenantId = 1L; previous.storeId = 11L;
        previous.battleId = 99L; previous.playerId = 301L; previous.actionType = "REBUY";
        previous.payloadJson = "{\"tableId\":10,\"seatNo\":4,\"assignmentId\":77}";
        when(actions.findByIdem("same-key")).thenReturn(previous);
        service.rebuy(99L, "P06-TEST", 10L, null, "same-key");
        verify(tableAssignments).requireLiveTableAccess(99L, 10L, 301L, "REBUY");
        verify(assets, never()).consumeItemForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyLong(),
                anyString(), anyString(), anyString(), anyString());
        verify(entrants, never()).updateById(any(BattlePlayerEntity.class));
        previous.playerId = 999L;
        assertThrows(BusinessException.class, () -> service.rebuy(99L, "P06-TEST", 10L, null, "same-key"));
    }

    @Test void zeroChipsKeepsSeatAndExplicitDropReleasesIt() {
        entrant.chips = 8000L;
        service.zeroChips(99L, "P06-TEST", 10L, "zero-once");
        assertEquals(0L, entrant.chips);
        assertEquals(10L, entrant.tableId);
        assertEquals(4, entrant.seatNo);
        verify(entrants, never()).clearSeat(anyLong(), anyLong(), anyLong(), anyLong(), anyInt());
        service.drop(99L, "P06-TEST", 10L, "玩家拒绝 Rebuy", "drop-once");
        verify(entrants).clearSeat(1L, 11L, 99L, 301L, 2);
        ArgumentCaptor<BattleActionEntity> recorded = ArgumentCaptor.forClass(BattleActionEntity.class);
        verify(actions, times(2)).insert(recorded.capture());
        assertEquals("DROP", recorded.getAllValues().get(1).actionType);
        assertTrue(recorded.getAllValues().get(1).payloadJson.contains("玩家拒绝 Rebuy"));
    }

    @Test void dropWithoutTableCannotBypassOriginalTableAuthorization() {
        assertThrows(BusinessException.class, () -> service.drop(99L, "P06-TEST", null, "伪造缺桌请求", "drop-no-table"));
        verify(battles, never()).lock(anyLong(), anyLong(), anyLong());
        verify(entrants, never()).clearSeat(anyLong(), anyLong(), anyLong(), anyLong(), anyInt());
        verify(actions, never()).insert(any(BattleActionEntity.class));
    }

    @Test void seatedWithdrawRequiresCurrentDealerAndOriginalTable() {
        service.withdraw(99L, "P06-TEST", 10L, "玩家确认退赛", "withdraw-once");

        verify(tableAssignments).requireLiveTableAccess(99L, 10L, 301L, "WITHDRAW");
        verify(entrants).clearSeat(1L, 11L, 99L, 301L, 3);
        ArgumentCaptor<BattleActionEntity> recorded = ArgumentCaptor.forClass(BattleActionEntity.class);
        verify(actions).insert(recorded.capture());
        assertEquals("WITHDRAW", recorded.getValue().actionType);
        assertEquals("withdraw-once", recorded.getValue().idempotencyKey);
        assertTrue(recorded.getValue().payloadJson.contains("\"tableId\":10"));
        assertTrue(recorded.getValue().payloadJson.contains("玩家确认退赛"));
    }

    @Test void seatedWithdrawRejectsMissingOrWrongTableWithoutSideEffects() {
        assertThrows(BusinessException.class, () -> service.withdraw(99L, "P06-TEST", null, "缺桌", "withdraw-no-table"));
        assertThrows(BusinessException.class, () -> service.withdraw(99L, "P06-TEST", 11L, "错桌", "withdraw-wrong-table"));
        verify(entrants, never()).clearSeat(anyLong(), anyLong(), anyLong(), anyLong(), anyInt());
        verify(actions, never()).insert(any(BattleActionEntity.class));
    }

    @Test void unseatedRegistrationKeepsLegacyWithdrawFlow() {
        entrant.status = 0; entrant.tableId = null; entrant.seatNo = null;
        service.withdraw(99L, "P06-TEST", null, null, null);

        verify(tableAssignments, never()).requireLiveTableAccess(anyLong(), anyLong(), anyLong(), anyString());
        verify(entrants).clearSeat(1L, 11L, 99L, 301L, 3);
        ArgumentCaptor<BattleActionEntity> recorded = ArgumentCaptor.forClass(BattleActionEntity.class);
        verify(actions).insert(recorded.capture());
        assertEquals("WITHDRAW", recorded.getValue().actionType);
        assertNull(recorded.getValue().idempotencyKey);
    }

    @Test void oldWithdrawKeyCannotBeReplayedAfterTableTransfer() {
        BattleActionEntity previous = new BattleActionEntity(); previous.tenantId = 1L; previous.storeId = 11L;
        previous.battleId = 99L; previous.playerId = 301L; previous.actionType = "WITHDRAW";
        previous.payloadJson = "{\"tableId\":10,\"seatNo\":4,\"assignmentId\":77}";
        when(actions.findByIdem("old-withdraw-key")).thenReturn(previous);
        doThrow(new BusinessException(com.somtop.common.api.ErrorCode.FORBIDDEN, "旧荷官已交班"))
                .when(tableAssignments).requireLiveTableAccess(99L, 10L, 301L, "WITHDRAW");

        assertThrows(BusinessException.class, () -> service.withdraw(99L, "P06-TEST", 10L, "旧键重放", "old-withdraw-key"));
        verify(entrants, never()).clearSeat(anyLong(), anyLong(), anyLong(), anyLong(), anyInt());
        verify(actions, never()).insert(any(BattleActionEntity.class));
    }

    @Test void detailKeepsEveryPlayersGameCardBalance() {
        BattlePlayerView first = new BattlePlayerView(); first.id = 1L; first.playerId = 301L;
        first.chips = 10000L; first.addOnCount = 0;
        BattlePlayerView second = new BattlePlayerView(); second.id = 2L; second.playerId = 302L;
        second.chips = 10000L; second.addOnCount = 0;
        when(entrants.listByBattle(1L, 11L, 99L)).thenReturn(List.of(first, second));
        doReturn(List.of(Map.of("player_id", 301L, "balance", 19L),
                Map.of("player_id", 302L, "balance", 19L))).when(jdbc).queryForList(anyString(), any(Object[].class));

        BattleDtos.BattleDetailVO detail = service.detail(99L);

        assertEquals(19L, detail.players().get(0).gameCardBalance());
        assertEquals(19L, detail.players().get(1).gameCardBalance());
    }
}
