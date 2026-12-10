package com.somtop.modules.battle.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.infrastructure.BattleMapper;
import com.somtop.modules.battle.infrastructure.BattleTableMapper;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleTableAssignmentServiceTest {
    private final BattleMapper battles = mock(BattleMapper.class);
    private final BattleTableMapper tables = mock(BattleTableMapper.class);
    private final MembershipMapper memberships = mock(MembershipMapper.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final BattleTableAssignmentService service = new BattleTableAssignmentService(
            battles, tables, memberships, mock(AuditService.class), jdbc);

    @AfterEach void tearDown() { TenantContext.clear(); }

    private void role(long userId, long storeId, String roleKey) {
        TenantContext.set(new TenantInfo(1L, 11L, userId, "dealer", userId));
        MembershipView role = new MembershipView(); role.storeId = storeId; role.roleKey = roleKey;
        when(memberships.listByUser(1L, userId)).thenReturn(List.of(role));
    }

    private void activeDealer(long dealerId) {
        doReturn(List.of(Map.of("id", 77L, "battle_id", 9L, "table_id", 10L, "dealer_id", dealerId)))
                .when(jdbc).queryForList(contains("bt_dealer_table_assignment"), any(Object[].class));
    }

    @Test void currentDealerCanOperateOriginalTableButOtherDealerCannot() {
        role(3L, 11L, "DEALER");
        activeDealer(3L);
        assertEquals(77L, service.requireLiveTableAccess(9L, 10L, 301L, "REBUY"));
        role(4L, 11L, "DEALER");
        activeDealer(3L);
        assertThrows(BusinessException.class, () -> service.requireLiveTableAccess(9L, 10L, 301L, "REBUY"));
    }

    @Test void unclaimedTableAndManagerCannotOperatePlayers() {
        role(3L, 11L, "DEALER");
        doReturn(List.of()).when(jdbc).queryForList(contains("bt_dealer_table_assignment"), any(Object[].class));
        assertThrows(BusinessException.class, () -> service.requireLiveTableAccess(9L, 10L, 301L, "DROP"));
        role(2L, 11L, "MANAGER");
        activeDealer(2L);
        assertThrows(BusinessException.class, () -> service.requireLiveTableAccess(9L, 10L, 301L, "ADD_ON"));
    }

    @Test void ordinaryDealerCannotTransferOrRevokeEvenWithPermissionToCreateBattles() {
        role(3L, 11L, "DEALER");
        assertThrows(BusinessException.class, () -> service.transfer(9L, 10L, 4L, "换班"));
        assertThrows(BusinessException.class, () -> service.revoke(9L, 10L, "撤销"));
        verify(jdbc, never()).update(contains("bt_dealer_table_assignment"), any(Object[].class));
        verify(battles, never()).lock(anyLong(), anyLong(), anyLong());
    }

    @Test void managerRoleFromAnotherStoreDoesNotOverrideCurrentDealerStore() {
        TenantContext.set(new TenantInfo(1L, 11L, 8L, "dealer", 8L));
        MembershipView managerElsewhere = new MembershipView(); managerElsewhere.storeId = 12L; managerElsewhere.roleKey = "MANAGER";
        MembershipView dealerHere = new MembershipView(); dealerHere.storeId = 11L; dealerHere.roleKey = "DEALER";
        when(memberships.listByUser(1L, 8L)).thenReturn(List.of(managerElsewhere, dealerHere));
        activeDealer(8L);
        assertEquals(77L, service.requireLiveTableAccess(9L, 10L, 301L, "CHIPS_ZERO"));
    }
}
