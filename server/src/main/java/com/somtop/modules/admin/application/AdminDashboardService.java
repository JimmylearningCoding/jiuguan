package com.somtop.modules.admin.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.battle.domain.WorkLogView;
import com.somtop.modules.battle.infrastructure.WorkLogMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

@Service
public class AdminDashboardService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final WorkLogMapper workLogMapper;
    private final String h5BaseUrl;

    public AdminDashboardService(JdbcTemplate jdbc, ObjectMapper objectMapper, WorkLogMapper workLogMapper,
                                 @Value("${somtop.h5.base-url:http://localhost:5276}") String h5BaseUrl) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.workLogMapper = workLogMapper;
        this.h5BaseUrl = h5BaseUrl.replaceAll("/$", "");
    }

    public List<WorkLogView> workLogs() {
        return workLogMapper.listAll(TenantContext.tenantId(), TenantContext.storeId(), 200);
    }

    public Map<String, Object> dashboard() {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime businessDayStart = now.toLocalDate().atTime(6, 0);
        if (now.isBefore(businessDayStart)) businessDayStart = businessDayStart.minusDays(1);
        LocalDateTime businessDayEnd = businessDayStart.plusDays(1);
        long revenue = query("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND status IN (1,3) AND deleted_at IS NULL AND paid_at>=? AND paid_at<?",
                tenantId, storeId, businessDayStart, businessDayEnd);
        long activeBattles = query("SELECT COUNT(1) FROM bt_battle WHERE tenant_id=? AND store_id=? AND status=2 AND deleted_at IS NULL", tenantId, storeId);
        long pendingOrders = query("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND status IN (0,1) AND deleted_at IS NULL", tenantId, storeId);
        long newPlayers = query("SELECT COUNT(1) FROM as_player WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND DATE(created_at)=CURDATE()", tenantId, storeId);
        long totalPlayers = query("SELECT COUNT(1) FROM as_player WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL", tenantId, storeId);
        long debt = query("SELECT COALESCE(SUM(amount_cent-paid_cent),0) FROM as_debt WHERE tenant_id=? AND store_id=? AND status=0 AND deleted_at IS NULL", tenantId, storeId);
        long balance = query("SELECT COALESCE(SUM(principal_cent+bonus_cent),0) FROM as_wallet WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL", tenantId, storeId);
        long todayOrders = query("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at>=? AND created_at<?",
                tenantId, storeId, businessDayStart, businessDayEnd);
        long todayBattles = query("SELECT COUNT(1) FROM bt_battle WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at>=? AND created_at<?",
                tenantId, storeId, businessDayStart, businessDayEnd);
        long currentParticipants = query("SELECT COUNT(DISTINCT bp.player_id) FROM bt_battle_player bp JOIN bt_battle b ON b.id=bp.battle_id " +
                "AND b.tenant_id=bp.tenant_id AND b.store_id=bp.store_id WHERE bp.tenant_id=? AND bp.store_id=? AND bp.deleted_at IS NULL " +
                "AND b.deleted_at IS NULL AND b.status=2 AND bp.status IN (0,1,5)", tenantId, storeId);
        long drinkCardStock = query("SELECT COALESCE(SUM(b.remaining),0) FROM as_item_batch b JOIN it_item i ON i.id=b.item_id " +
                "AND i.tenant_id=b.tenant_id AND i.store_id=b.store_id WHERE b.tenant_id=? AND b.store_id=? AND b.deleted_at IS NULL " +
                "AND i.item_type='DRINK_CARD' AND b.remaining>0 AND (b.expire_at IS NULL OR b.expire_at>NOW(3))", tenantId, storeId);
        long validGifts = query("SELECT COUNT(1) FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND status=0 " +
                "AND deleted_at IS NULL AND (expire_at IS NULL OR expire_at>NOW(3))", tenantId, storeId);
        long giftExpiring7 = query("SELECT COUNT(1) FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND status=0 " +
                "AND deleted_at IS NULL AND expire_at>=NOW(3) AND expire_at<NOW(3)+INTERVAL 7 DAY", tenantId, storeId);
        long giftRemaining = validGifts;
        long unrefundedClosedOrders = query("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND status=3 AND deleted_at IS NULL", tenantId, storeId);
        Map<String, Object> store = new LinkedHashMap<>(jdbc.queryForMap("SELECT id,name,address,logo_url AS logoUrl,banner_url AS bannerUrl,settings_json AS settingsJson FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", storeId, tenantId));
        Map<String, Object> settings = readSettings(String.valueOf(store.remove("settingsJson")));
        settings.putIfAbsent("dealerAdjustmentEnabled", true);
        settings.putIfAbsent("watermarkEnabled", true);
        settings.putIfAbsent("rebuyLimit", 0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("revenueCent", revenue);
        result.put("businessDayStart", businessDayStart.toString());
        result.put("businessDayEnd", businessDayEnd.toString());
        result.put("activeBattles", activeBattles);
        result.put("pendingOrders", pendingOrders);
        result.put("newPlayers", newPlayers);
        result.put("totalPlayers", totalPlayers);
        result.put("debtCent", debt);
        result.put("balanceCent", balance);
        result.put("todayOrders", todayOrders);
        result.put("todayBattles", todayBattles);
        result.put("currentParticipants", currentParticipants);
        result.put("drinkCardStock", drinkCardStock);
        result.put("validGifts", validGifts);
        result.put("giftRemaining", giftRemaining);
        result.put("giftExpiring7", giftExpiring7);
        result.put("unrefundedClosedOrders", unrefundedClosedOrders);
        result.put("store", store);
        result.put("settings", settings);
        result.put("h5Url", h5BaseUrl + "/?storeId=" + storeId);
        return result;
    }

    public Map<String, Object> updateSettings(Map<String, Object> patch) {
        if (patch == null || patch.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "设置不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT settings_json FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", TenantContext.storeId(), TenantContext.tenantId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在");
        Map<String, Object> settings = readSettings(String.valueOf(rows.get(0).get("settings_json")));
        settings.putAll(patch);
        try {
            jdbc.update("UPDATE tn_store SET settings_json=?,updated_at=NOW(3) WHERE id=? AND tenant_id=?", objectMapper.writeValueAsString(settings), TenantContext.storeId(), TenantContext.tenantId());
        } catch (Exception e) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存设置失败"); }
        return settings;
    }

    public void updateLogo(String logoUrl) {
        jdbc.update("UPDATE tn_store SET logo_url=?,updated_at=NOW(3) WHERE id=? AND tenant_id=?", logoUrl, TenantContext.storeId(), TenantContext.tenantId());
    }

    private Map<String, Object> readSettings(String json) {
        try {
            if (json == null || "null".equals(json) || json.isBlank()) return new LinkedHashMap<>();
            return objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (Exception e) { return new LinkedHashMap<>(); }
    }

    private long query(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
