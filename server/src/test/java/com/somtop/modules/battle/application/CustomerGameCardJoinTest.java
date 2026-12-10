package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattleTableEntity;
import com.somtop.modules.battle.domain.BattlePlayerEntity;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CustomerGameCardJoinTest {
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void insufficientGameCardsNeverCreateDebtOrRegistration() {
        TenantContext.set(new TenantInfo(1L, 11L, 201L, "customer", 201L));
        BattleMapper battles = mock(BattleMapper.class);
        BattleTableMapper tables = mock(BattleTableMapper.class);
        BattlePlayerMapper entrants = mock(BattlePlayerMapper.class);
        PlayerMapper players = mock(PlayerMapper.class);
        AssetService assets = mock(AssetService.class);
        BattleService service = new BattleService(battles, tables, entrants, mock(BattleActionMapper.class),
                mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class), players, assets,
                mock(MembershipMapper.class), new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class), mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));
        BattleEntity battle = new BattleEntity();
        battle.id = 8L; battle.status = 0; battle.openTime = LocalDateTime.now().minusHours(1);
        battle.startTime = LocalDateTime.now().plusHours(1);
        battle.snapshotJson = "{\"config\":{\"gameCard\":{\"itemId\":1006,\"entryQty\":2}}}";
        PlayerEntity player = new PlayerEntity(); player.id = 301L; player.sid = "TEST-301";
        BattleTableEntity table = new BattleTableEntity(); table.seatCount = 9;
        when(battles.lock(8L, 1L, 11L)).thenReturn(battle);
        when(players.findByCustomer(1L, 11L, 201L)).thenReturn(player);
        when(tables.listByBattle(1L, 11L, 8L)).thenReturn(List.of(table));
        doThrow(new BusinessException(com.somtop.common.api.ErrorCode.BUSINESS_ERROR, "券卡余额不足"))
                .when(assets).consumeItemForBiz(eq(1L), eq(11L), eq(301L), eq(1006L), eq(2L),
                        eq("BATTLE_JOIN"), eq("BATTLE-8"), eq("battle:8:join:301"), anyString());
        assertThrows(BusinessException.class, () -> service.joinCustomer(8L));
        verify(entrants, never()).insert(any(BattlePlayerEntity.class));
        verify(assets, never()).createDebtForBiz(anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString());
    }
}
