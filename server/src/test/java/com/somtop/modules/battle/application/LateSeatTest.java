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
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.List;
import java.time.LocalDateTime;

class LateSeatTest {
    final BattleMapper battles = mock(BattleMapper.class);
    final BattleTableMapper tables = mock(BattleTableMapper.class);
    final BattlePlayerMapper entrants = mock(BattlePlayerMapper.class);
    final PlayerMapper players = mock(PlayerMapper.class);
    final AssetService assets = mock(AssetService.class);
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final BattleClockService clock = mock(BattleClockService.class);
    final BattleService service = new BattleService(battles, tables, entrants, mock(BattleActionMapper.class),
            mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class), players, assets,
            mock(MembershipMapper.class), new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class),
            mock(BattleTableAssignmentService.class), jdbc);
    final BattleEntity battle = new BattleEntity();
    final BattleService.LateOffer offer = new BattleService.LateOffer(70, 2, 15000);

    @org.junit.jupiter.api.BeforeEach void setup() {
        TenantContext.set(new TenantInfo(1L, 11L, 201L, "customer", 201L));
        service.setClockService(clock);
        battle.id = 8L; battle.status = 2; battle.startTime = LocalDateTime.now();
        battle.snapshotJson = """
            {"config":{"gameCard":{"itemId":15,"entryQty":1,"rebuyQty":2},
            "chipConfig":{"initial":30000,"rebuyChips":15000},
            "liveEventRules":{"allowLateSeat":true,"rebuyCutoffMinutes":30}}}
            """;
        when(battles.lock(8L,1L,11L)).thenReturn(battle);
        when(battles.findOne(8L,1L,11L)).thenReturn(battle);
        PlayerEntity me = new PlayerEntity(); me.id = 301L;
        when(players.findByCustomer(1L,11L,201L)).thenReturn(me);
        BattleTableEntity table = new BattleTableEntity(); table.id = 9L; table.roomId = 5L; table.seatCount = 9;
        when(tables.lockOne(9L,1L,11L,8L)).thenReturn(table);
        when(entrants.countSeated(1L,11L,8L)).thenReturn(8);
        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq(1L),eq(11L),eq(8L))).thenReturn(0);
        when(jdbc.queryForList(anyString(),eq(Long.class),eq(1L),eq(11L),eq(8L),eq(9L),eq(2))).thenReturn(List.of(70L));
    }
    @AfterEach void clear() { TenantContext.clear(); }
    void join() { service.lateJoin(8L,5L,9L,2,offer); }
    void denied() {
        assertThrows(BusinessException.class, this::join);
        verifyNoInteractions(assets);
        verify(entrants,never()).insert(any(BattlePlayerEntity.class));
    }
    @Test void defaultAppliesOnlyToUnsetTemplateRules() throws Exception {
        var config = new ObjectMapper().readTree(battle.snapshotJson).path("config");
        var rules = (com.fasterxml.jackson.databind.node.ObjectNode) config.path("liveEventRules");
        rules.remove("allowLateSeat");
        assertEquals(true, BattleTemplateService.withSeatDefault(config).at("/liveEventRules/allowLateSeat").booleanValue());
        rules.put("allowLateSeat", false);
        assertEquals(false, BattleTemplateService.withSeatDefault(config).at("/liveEventRules/allowLateSeat").booleanValue());
    }
    @Test void noFlagOrNoRebuy() {
        String original = battle.snapshotJson;
        battle.snapshotJson = original.replace("allowLateSeat","other");
        denied();
        battle.snapshotJson = original.replace("rebuyQty","other");
        denied();
    }
    @Test void fixedCutoff() { battle.startTime = LocalDateTime.now().minusMinutes(31); denied(); }
    @Test void tierClosedOrChanged() {
        battle.snapshotJson = battle.snapshotJson.replace("\"initial\":30000", """
            "rebuyMode":"LEVELS","rebuyTiers":[{"fromLevel":1,"toLevel":1,"chips":10000}]
            """);
        denied();
        when(clock.state(8L)).thenReturn(new BattleClockService.State(8L,"RUNNING",0,60,
                new BattleClockService.Stage("LEVEL",1,60,1,2,0),null,1,60000,1));
        assertEquals(10000, service.lateOffer(8L,9L,2).chips());
        denied();
    }
    @Test void moveInProgress() {
        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq(1L),eq(11L),eq(8L))).thenReturn(1);
        denied();
    }
    @Test void winnerCannotBeChallenged() { when(entrants.countSeated(1L,11L,8L)).thenReturn(1); denied(); }
    @Test void staleVacancy() {
        assertThrows(BusinessException.class, () -> service.lateJoin(8L,5L,9L,2,new BattleService.LateOffer(69,2,15000)));
        assertThrows(BusinessException.class, () -> service.lateJoin(8L,5L,9L,3,offer));
        verifyNoInteractions(assets);
    }
    @Test void fixedOfferAndRetry() {
        assertEquals(offer,service.lateOffer(8L,9L,2));
        join();
        var arg = org.mockito.ArgumentCaptor.forClass(BattlePlayerEntity.class);
        verify(entrants).insert(arg.capture());
        BattlePlayerEntity bp = arg.getValue();
        assertEquals(15000L,bp.chips); assertEquals(0,bp.rebuyCount); assertEquals(1,bp.status);
        when(entrants.lock(1L,11L,8L,301L)).thenReturn(bp);
        join();
        verify(assets).consumeItemForBiz(1L,11L,301L,15L,2L,"BATTLE_JOIN","BATTLE-8","battle:8:join:301","中途补位扣游戏卡");
        verifyNoMoreInteractions(assets);
    }
}
