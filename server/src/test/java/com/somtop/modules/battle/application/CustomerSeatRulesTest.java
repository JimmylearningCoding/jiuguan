package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.SeatRequest;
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

class CustomerSeatRulesTest {
    @AfterEach void clear() { TenantContext.clear(); }

    @Test void customerCannotSeatBeforeOpeningOrClaimAnotherRoom() {
        TenantContext.set(new TenantInfo(1L, 11L, 201L, "customer", 201L));
        BattleMapper battles = mock(BattleMapper.class);
        BattleTableMapper tables = mock(BattleTableMapper.class);
        BattlePlayerMapper entrants = mock(BattlePlayerMapper.class);
        PlayerMapper players = mock(PlayerMapper.class);
        BattleService service = new BattleService(battles, tables, entrants, mock(BattleActionMapper.class),
                mock(WorkLogMapper.class), mock(TemplateMapper.class), mock(RoomMapper.class), players, mock(AssetService.class),
                mock(MembershipMapper.class), new ObjectMapper(), mock(AuditService.class), mock(RankRewardService.class), mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));
        PlayerEntity customer = new PlayerEntity(); customer.id = 301L;
        when(players.findByCustomer(1L, 11L, 201L)).thenReturn(customer);
        BattleEntity battle = new BattleEntity(); battle.id = 8L; battle.status = 0;
        when(battles.lock(8L, 1L, 11L)).thenReturn(battle);
        assertThrows(BusinessException.class, () -> service.seatCustomer(8L, new SeatRequest(9L, 2), 5L));

        battle.status = 1;
        BattlePlayerEntity entrant = new BattlePlayerEntity(); entrant.status = 0;
        when(entrants.lock(1L, 11L, 8L, 301L)).thenReturn(entrant);
        BattleTableEntity table = new BattleTableEntity(); table.id = 9L; table.roomId = 6L; table.seatCount = 8;
        when(tables.findOne(9L, 1L, 11L, 8L)).thenReturn(table);
        assertThrows(BusinessException.class, () -> service.seatCustomer(8L, new SeatRequest(9L, 2), 5L));
        verify(entrants, never()).updateById(any(BattlePlayerEntity.class));
    }
}
