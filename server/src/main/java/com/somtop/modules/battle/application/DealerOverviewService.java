package com.somtop.modules.battle.application;

import com.somtop.common.context.TenantContext;
import com.somtop.modules.battle.domain.WorkLogView;
import com.somtop.modules.battle.infrastructure.WorkLogMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class DealerOverviewService {
    private final JdbcTemplate jdbc;
    private final WorkLogMapper workLogMapper;

    public DealerOverviewService(JdbcTemplate jdbc, WorkLogMapper workLogMapper) {
        this.jdbc = jdbc;
        this.workLogMapper = workLogMapper;
    }

    public Map<String, Object> overview() {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), dealerId = TenantContext.userId();
        long todaySales = jdbc.queryForObject("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND status IN (1,3) AND deleted_at IS NULL AND DATE(paid_at)=CURDATE()", Long.class, tenantId, storeId);
        long todayOrders = jdbc.queryForObject("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND DATE(created_at)=CURDATE()", Long.class, tenantId, storeId);
        long activeBattles = jdbc.queryForObject("SELECT COUNT(1) FROM bt_battle WHERE tenant_id=? AND store_id=? AND status=2 AND deleted_at IS NULL", Long.class, tenantId, storeId);
        long todaySettled = jdbc.queryForObject("SELECT COUNT(1) FROM bt_battle WHERE tenant_id=? AND store_id=? AND status=3 AND deleted_at IS NULL AND DATE(settled_at)=CURDATE()", Long.class, tenantId, storeId);
        long players = jdbc.queryForObject("SELECT COUNT(1) FROM as_player WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL", Long.class, tenantId, storeId);
        long workMinutes = jdbc.queryForObject("SELECT COALESCE(SUM(minutes),0) FROM bt_work_log WHERE tenant_id=? AND store_id=? AND dealer_id=? AND deleted_at IS NULL AND DATE(created_at)=CURDATE()", Long.class, tenantId, storeId, dealerId);
        return Map.of("todaySalesCent", todaySales, "todayOrders", todayOrders, "activeBattles", activeBattles,
                "todaySettled", todaySettled, "playerCount", players, "workMinutes", workMinutes);
    }

    public List<WorkLogView> workLogs() {
        return workLogMapper.listByDealer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(), 50);
    }
}
