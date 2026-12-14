package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.CreateBattleRequest;
import com.somtop.modules.battle.domain.BattleTemplateEntity;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.RoomEntity;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BattleServiceCreateTest {
    @AfterEach void cleanUp() { TenantContext.clear(); }

    @Test void rejectsSingleTableForMultiTemplateAndOccupiedSecondTable() {
        TenantContext.set(new TenantInfo(1L, 2L, 3L, "dealer", 3L));
        BattleMapper battles = mock(BattleMapper.class);
        BattleTableMapper tables = mock(BattleTableMapper.class);
        TemplateMapper templates = mock(TemplateMapper.class);
        RoomMapper rooms = mock(RoomMapper.class);
        MembershipMapper memberships = mock(MembershipMapper.class);
        MembershipView manager = new MembershipView(); manager.storeId = 2L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 3L)).thenReturn(List.of(manager));
        BattleService service = new BattleService(battles, tables, mock(BattlePlayerMapper.class),
                mock(BattleActionMapper.class), mock(WorkLogMapper.class), templates, rooms, mock(PlayerMapper.class),
                mock(AssetService.class), memberships, new ObjectMapper(), mock(AuditService.class),
                mock(RankRewardService.class), mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));
        BattleTemplateEntity template = new BattleTemplateEntity();
        template.status = 1; template.tableMode = "MULTI";
        when(templates.findOne(8L, 1L, 2L)).thenReturn(template);
        var now = LocalDateTime.now();
        assertThrows(BusinessException.class, () -> service.create(new CreateBattleRequest(8L, List.of(4L), "赛", now, now.plusHours(1), null, null), "once"));
        assertThrows(BusinessException.class, () -> service.create(new CreateBattleRequest(8L, List.of(4L, 4L), "赛", now, now.plusHours(1), null, null), null));

        RoomEntity first = new RoomEntity(); first.id = 4L; first.status = 1; first.name = "一桌";
        RoomEntity second = new RoomEntity(); second.id = 5L; second.status = 1; second.name = "二桌";
        when(rooms.lockOne(4L, 1L, 2L)).thenReturn(first);
        when(rooms.lockOne(5L, 1L, 2L)).thenReturn(second);
        when(battles.countActiveByRoom(1L, 2L, 5L)).thenReturn(1);
        assertThrows(BusinessException.class, () -> service.create(new CreateBattleRequest(8L, List.of(5L, 4L), "赛", now, now.plusHours(1), null, null), null));
        verify(rooms).lockOne(4L, 1L, 2L);
        verify(rooms).lockOne(5L, 1L, 2L);
        verify(battles, never()).insert(any(BattleEntity.class));
    }

    @Test void dealerCannotCreateMultiTableBattle() {
        TenantContext.set(new TenantInfo(1L, 2L, 3L, "dealer", 3L));
        TemplateMapper templates = mock(TemplateMapper.class);
        BattleTemplateEntity template = new BattleTemplateEntity();
        template.status = 1; template.tableMode = "MULTI"; template.battleType = "MTT";
        when(templates.findOne(8L, 1L, 2L)).thenReturn(template);
        BattleMapper battles = mock(BattleMapper.class);
        BattleService service = new BattleService(battles, mock(BattleTableMapper.class), mock(BattlePlayerMapper.class),
                mock(BattleActionMapper.class), mock(WorkLogMapper.class), templates, mock(RoomMapper.class), mock(PlayerMapper.class),
                mock(AssetService.class), mock(MembershipMapper.class), new ObjectMapper(), mock(AuditService.class),
                mock(RankRewardService.class), mock(BattleTableAssignmentService.class), mock(JdbcTemplate.class));
        var now = LocalDateTime.now();
        assertThrows(BusinessException.class, () -> service.create(
                new CreateBattleRequest(8L, List.of(4L, 5L), "多桌赛", now, now.plusHours(1), null, null), null));
        verify(battles, never()).insert(any(BattleEntity.class));
    }
}
