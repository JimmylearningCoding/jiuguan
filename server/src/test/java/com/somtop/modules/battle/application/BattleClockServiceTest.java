package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BattleClockServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final MembershipMapper memberships = mock(MembershipMapper.class);
    private final AuditService audit = mock(AuditService.class);
    private final BattleClockService service = new BattleClockService(jdbc, new ObjectMapper(), memberships, audit);
    private static final String SNAPSHOT = "{\"config\":{\"blind\":[" +
            "{\"kind\":\"BLIND\",\"dur\":20,\"sb\":100,\"bb\":200,\"ante\":0}," +
            "{\"kind\":\"BLIND\",\"dur\":20,\"sb\":200,\"bb\":400,\"ante\":0}," +
            "{\"kind\":\"BREAK\",\"dur\":10}," +
            "{\"kind\":\"BLIND\",\"dur\":20,\"sb\":300,\"bb\":600,\"ante\":100}]}}";

    @BeforeEach void setUp() { TenantContext.set(new TenantInfo(1L, 11L, 7L, "dealer", 7L)); }
    @AfterEach void tearDown() { TenantContext.clear(); }

    private void battle(int minutesAgo) {
        battle(minutesAgo, 1L, 7L);
    }

    private void battle(int minutesAgo, long tableCount, long createdBy) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", 88L); row.put("status", 2); row.put("snapshotJson", SNAPSHOT);
        row.put("startTime", Timestamp.valueOf(LocalDateTime.now().minusMinutes(minutesAgo)));
        row.put("tableCount", tableCount); row.put("tableId", 22L); row.put("battleType", tableCount > 1 ? "MTT" : "SNG");
        row.put("createdBy", createdBy);
        when(jdbc.queryForList(startsWith("SELECT b.id"), eq(88L), eq(1L), eq(11L))).thenReturn(List.of(row));
        lenient().when(jdbc.queryForList(startsWith("SELECT * FROM bt_battle_clock"), eq(88L), eq(1L), eq(11L)))
                .thenReturn(List.of());
    }

    @Test void derivesBreakAcrossRestartAndClosesRebuyAfterConfiguredLevel() {
        battle(45);
        BattleClockService.State state = service.state(88L);
        assertEquals("RUNNING", state.phase());
        assertEquals(2, state.stageIndex());
        assertEquals("BREAK", state.current().kind());
        assertEquals(0, state.current().level());
        assertTrue(state.remainingSeconds() > 280 && state.remainingSeconds() <= 300);
        assertThrows(BusinessException.class, () -> service.requireBeforeCutoff(88L, 2));
        service.requireBeforeCutoff(88L, 3);
    }

    @Test void unassignedDealerCannotControlClock() {
        battle(1);
        MembershipView dealer = new MembershipView(); dealer.storeId = 11L; dealer.roleKey = "DEALER";
        when(memberships.listByUser(1L, 7L)).thenReturn(List.of(dealer));
        when(jdbc.queryForObject(startsWith("SELECT COUNT(1) FROM bt_dealer_table_assignment"), eq(Integer.class),
                eq(1L), eq(11L), eq(88L), eq(22L), eq(7L))).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.control(88L, "PAUSE", null));
    }

    @Test void multiTableClockCanOnlyBeControlledByCreatingManager() {
        battle(1, 3L, 9L);
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 7L)).thenReturn(List.of(manager));
        assertEquals("RUNNING", service.state(88L).phase());
        assertThrows(BusinessException.class, () -> service.control(88L, "PAUSE", null));
        verify(jdbc, never()).update(startsWith("UPDATE bt_battle_clock"), any(), any(), any(), any(), any(), any(), any());
    }

    @Test void managerPausesFromPersistedAnchorAndWritesRemainingTime() {
        battle(1);
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 7L)).thenReturn(List.of(manager));
        Map<String, Object> clock = new HashMap<>();
        clock.put("stage_index", 0); clock.put("remaining_seconds", 1200); clock.put("paused", 0);
        clock.put("running_since", Timestamp.valueOf(LocalDateTime.now().minusMinutes(1)));
        when(jdbc.queryForList(startsWith("SELECT * FROM bt_battle_clock"), eq(88L), eq(1L), eq(11L)))
                .thenReturn(List.of(clock));
        BattleClockService.State paused = service.control(88L, "PAUSE", null);
        assertEquals("PAUSED", paused.phase());
        assertTrue(paused.remainingSeconds() >= 1138 && paused.remainingSeconds() <= 1140);
        verify(jdbc).update(startsWith("UPDATE bt_battle_clock"), eq(0), intThat(v -> v >= 1138 && v <= 1140),
                isNull(), eq(1), eq(88L), eq(1L), eq(11L));
    }

    @Test void resumesPausedClockWhenJdbcReturnsBooleanWithoutRunningAnchor() {
        battle(1);
        MembershipView manager = new MembershipView(); manager.storeId = 11L; manager.roleKey = "MANAGER";
        when(memberships.listByUser(1L, 7L)).thenReturn(List.of(manager));
        Map<String, Object> clock = new HashMap<>();
        clock.put("stage_index", 0); clock.put("remaining_seconds", 905);
        clock.put("paused", true); clock.put("running_since", null);
        when(jdbc.queryForList(startsWith("SELECT * FROM bt_battle_clock"), eq(88L), eq(1L), eq(11L)))
                .thenReturn(List.of(clock));
        BattleClockService.State paused = service.state(88L);
        assertEquals("PAUSED", paused.phase());
        assertEquals(905, paused.remainingSeconds());
        BattleClockService.State resumed = service.control(88L, "RESUME", null);
        assertEquals("RUNNING", resumed.phase());
        assertEquals(905, resumed.remainingSeconds());
        verify(jdbc).update(startsWith("UPDATE bt_battle_clock"), eq(0), eq(905),
                any(Timestamp.class), eq(0), eq(88L), eq(1L), eq(11L));
    }
}
