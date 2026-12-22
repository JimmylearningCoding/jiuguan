package com.somtop.modules.battle.application;

import com.somtop.common.context.TenantContext;
import com.somtop.modules.battle.domain.WorkLogView;
import com.somtop.modules.battle.infrastructure.WorkLogMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
public class DealerOverviewService {
    private final JdbcTemplate jdbc;
    private final WorkLogMapper workLogMapper;

    public DealerOverviewService(JdbcTemplate jdbc, WorkLogMapper workLogMapper) {
        this.jdbc = jdbc;
        this.workLogMapper = workLogMapper;
    }

    public Map<String, Object> overview(String period) {
        if (!List.of("today", "yesterday", "seven").contains(period)) throw new com.somtop.common.exception.BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "统计周期无效");
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), dealerId = TenantContext.userId();
        LocalDate start = "yesterday".equals(period) ? LocalDate.now().minusDays(1) : "seven".equals(period) ? LocalDate.now().minusDays(6) : LocalDate.now();
        LocalDate end = "yesterday".equals(period) ? LocalDate.now() : LocalDate.now().plusDays(1);
        LocalDateTime from = start.atStartOfDay(), until = end.atStartOfDay();
        long packageSales = jdbc.queryForObject("SELECT COALESCE(SUM(p.amount_cent),0) FROM pm_payment p JOIN od_order o ON o.id=CAST(p.biz_id AS UNSIGNED) AND o.tenant_id=p.tenant_id AND o.store_id=p.store_id AND o.delivery_type IN ('PACKAGE_POS','PACKAGE_ONLINE') AND o.deleted_at IS NULL WHERE p.tenant_id=? AND p.store_id=? AND p.biz_type='ORDER' AND p.status=1 AND p.method IN ('POS_CARD','POS_QR','LAKALA') AND p.deleted_at IS NULL AND p.paid_at>=? AND p.paid_at<?", Long.class, tenantId, storeId, from, until);
        long packageOrders = jdbc.queryForObject("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND delivery_type IN ('PACKAGE_POS','PACKAGE_ONLINE') AND deleted_at IS NULL AND created_at>=? AND created_at<?", Long.class, tenantId, storeId, from, until);
        long gameCards = jdbc.queryForObject("SELECT COALESCE(-SUM(change_qty),0) FROM as_item_log WHERE tenant_id=? AND store_id=? AND biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON') AND change_qty<0 AND deleted_at IS NULL AND created_at>=? AND created_at<?", Long.class, tenantId, storeId, from, until);
        long drinkUnits = jdbc.queryForObject("SELECT COALESCE(-SUM(change_qty),0) FROM as_item_log WHERE tenant_id=? AND store_id=? AND biz_type='DRINK_ORDER' AND change_qty<0 AND deleted_at IS NULL AND created_at>=? AND created_at<?", Long.class, tenantId, storeId, from, until);
        long activeBattles = jdbc.queryForObject("SELECT COUNT(1) FROM bt_battle WHERE tenant_id=? AND store_id=? AND status=2 AND deleted_at IS NULL", Long.class, tenantId, storeId);
        long workMinutes = jdbc.queryForObject("SELECT COALESCE(SUM(minutes),0) FROM bt_work_log WHERE tenant_id=? AND store_id=? AND dealer_id=? AND deleted_at IS NULL AND created_at>=? AND created_at<?", Long.class, tenantId, storeId, dealerId, from, until);
        return Map.of("period", period, "packageSalesCent", packageSales, "packageOrders", packageOrders,
                "gameCardsConsumed", gameCards, "drinkCardUnitsConsumed", drinkUnits,
                "activeBattles", activeBattles, "workMinutes", workMinutes);
    }

    public List<WorkLogView> workLogs(String period) {
        if (!List.of("week", "month").contains(period)) throw new com.somtop.common.exception.BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "工时周期无效");
        LocalDate start = "month".equals(period) ? LocalDate.now().withDayOfMonth(1) : LocalDate.now().minusDays(6);
        return workLogMapper.listByDealerSince(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(), start.atStartOfDay(), 100);
    }

    public Map<String, Object> consumptionRanking(String period, int page) {
        if (!List.of("week", "month").contains(period)) throw new com.somtop.common.exception.BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "榜单周期无效");
        LocalDate start = "month".equals(period) ? LocalDate.now().withDayOfMonth(1) : LocalDate.now().minusDays(6);
        int safePage = Math.max(1, Math.min(page, 1000));
        String base = " FROM as_item_log l JOIN as_player p ON p.id=l.player_id AND p.tenant_id=l.tenant_id AND p.store_id=l.store_id WHERE l.tenant_id=? AND l.store_id=? AND l.biz_type='DRINK_ORDER' AND l.change_qty<0 AND l.deleted_at IS NULL AND l.created_at>=? AND p.deleted_at IS NULL GROUP BY p.id,p.name,p.sid";
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT p.name,p.sid,-SUM(l.change_qty) AS units" + base + " ORDER BY units DESC,p.id LIMIT 20 OFFSET ?", TenantContext.tenantId(), TenantContext.storeId(), start.atStartOfDay(), (safePage - 1) * 20);
        return Map.of("rows", rows, "page", safePage, "period", period);
    }
}
