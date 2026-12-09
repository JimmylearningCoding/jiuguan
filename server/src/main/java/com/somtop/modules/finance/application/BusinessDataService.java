package com.somtop.modules.finance.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class BusinessDataService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SNAP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    public BusinessDataService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> summary(String startRaw, String endRaw, String groupBy, String playerSid, String nickname) {
        LocalDate start = parse(startRaw), end = parse(endRaw);
        if (start == null) start = LocalDate.now().withDayOfMonth(1);
        if (end == null) end = LocalDate.now();
        if (end.isBefore(start)) throw new BusinessException(ErrorCode.BAD_REQUEST, "结束日期不能早于开始日期");
        String startAt = start + " 00:00:00", endAt = end + " 23:59:59";
        Long playerId = playerId(playerSid, nickname);
        String pf = playerId == null ? "" : " AND player_id=" + playerId;
        long recharge = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_recharge WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long direct = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND biz_type='ORDER' AND method NOT IN ('BALANCE','TICKET','DEBT','COMP') AND paid_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long receipts = recharge + direct;
        long cashRefund = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_refund WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND method IN ('CASH','POS_CARD','POS_QR','TRANSFER') AND refunded_at BETWEEN ? AND ?", startAt, endAt);
        long netReceipts = receipts - cashRefund;
        long walletConsumption = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=2 AND biz_type IN ('ORDER','BATTLE','REBUY') AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long walletRefund = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type='REFUND' AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long consumption = walletConsumption + direct - cashRefund - walletRefund;
        long manualPrincipal = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type IN ('ADJUST','DEBT_CLEAR') AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long ticketConsumed = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='TICKET' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), startAt, endAt);
        long ticketRefund = sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty>0 AND i.item_type='TICKET' AND l.biz_type='REFUND' AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), startAt, endAt);
        long cardConsumed = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='DRINK_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), startAt, endAt);
        long cardRefund = sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty>0 AND i.item_type='DRINK_CARD' AND l.biz_type='REFUND' AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), startAt, endAt);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("start", start.toString()); out.put("end", end.toString()); out.put("groupBy", groupBy == null || groupBy.isBlank() ? "day" : groupBy);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("receiptsCent", receipts); summary.put("rechargeReceiptsCent", recharge); summary.put("directReceiptsCent", direct);
        summary.put("manualReceiptsCent", 0); summary.put("manualPrincipalCreditCent", manualPrincipal); summary.put("cashRefundCent", cashRefund);
        summary.put("directRefundCent", cashRefund); summary.put("netReceiptsCent", netReceipts); summary.put("consumptionCent", consumption);
        summary.put("walletConsumptionCent", walletConsumption); summary.put("principalConsumptionCent", walletConsumption); summary.put("bonusConsumptionCent", 0);
        summary.put("walletRefundCent", walletRefund); summary.put("principalRefundCent", walletRefund); summary.put("bonusRefundCent", 0);
        summary.put("ticketConsumedCount", (double) ticketConsumed); summary.put("ticketRefundCount", (double) ticketRefund); summary.put("ticketNetCount", (double) (ticketConsumed - ticketRefund));
        summary.put("cardConsumedCount", (double) cardConsumed); summary.put("cardRefundCount", (double) cardRefund); summary.put("cardNetCount", (double) (cardConsumed - cardRefund));
        out.put("summary", summary);
        long principal = sum("SELECT COALESCE(SUM(principal_cent),0) FROM as_wallet WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" + pf);
        long bonus = sum("SELECT COALESCE(SUM(bonus_cent),0) FROM as_wallet WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" + pf);
        long debt = sum("SELECT COALESCE(SUM(amount_cent-paid_cent),0) FROM as_debt WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=0" + pf);
        List<Map<String, Object>> holdings = jdbc.queryForList("SELECT b.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,SUM(b.remaining) AS quantity FROM as_item_batch b JOIN it_item i ON i.id=b.item_id WHERE b.tenant_id=? AND b.store_id=? AND b.deleted_at IS NULL AND b.remaining>0 AND (b.expire_at IS NULL OR b.expire_at>NOW())" + (playerId == null ? "" : " AND b.player_id=" + playerId) + " GROUP BY b.item_id,i.name,i.item_type ORDER BY i.item_type,b.item_id", tid(), sid());
        long ticketCount = holdings.stream().filter(h -> "TICKET".equals(String.valueOf(h.get("itemType")))).mapToLong(h -> ((Number) h.get("quantity")).longValue()).sum();
        long cardCount = holdings.stream().filter(h -> "DRINK_CARD".equals(String.valueOf(h.get("itemType")))).mapToLong(h -> ((Number) h.get("quantity")).longValue()).sum();
        long gifts = sum("SELECT COUNT(1) FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=0" + pf);
        Map<String, Object> assets = new LinkedHashMap<>();
        assets.put("principalCent", principal); assets.put("bonusCent", bonus); assets.put("availableCent", principal + bonus);
        assets.put("ticketCount", (double) ticketCount); assets.put("cardCount", (double) cardCount); assets.put("holdings", holdings);
        assets.put("debtCent", debt); assets.put("storedBottleCount", (double) gifts); assets.put("snapshotTime", LocalDateTime.now().format(SNAP));
        out.put("currentAssets", assets);
        out.put("trend", trend(start, end, playerId));
        out.put("ticketConsumption", ticketConsumption(startAt, endAt, playerId));
        out.put("rankings", rankings(startAt, endAt));
        out.put("details", details(startAt, endAt, playerId));
        out.put("rules", List.of(
                "实收仅包含系统确认的充值与直接付款，余额、券卡消费不重复计入。",
                "消费金额为直接付款与钱包消费扣除退款；充值不算消费，券卡只统计数量。",
                "退款按成功时间冲减期间；当前资产为查询时快照，不受日期回溯。",
                "使用北京时间自然日，跨期退款可能使当期净额为负。"));
        out.put("warnings", List.of());
        return out;
    }

    private List<Map<String, Object>> trend(LocalDate start, LocalDate end, Long playerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String pf = playerId == null ? "" : " AND player_id=" + playerId;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            String a = d + " 00:00:00", b = d + " 23:59:59";
            long recharge = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_recharge WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at BETWEEN ? AND ?" + pf, a, b);
            long direct = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND biz_type='ORDER' AND method NOT IN ('BALANCE','TICKET','DEBT','COMP') AND paid_at BETWEEN ? AND ?" + pf, a, b);
            long refund = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_refund WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND refunded_at BETWEEN ? AND ?", a, b);
            long wallet = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=2 AND biz_type IN ('ORDER','BATTLE','REBUY') AND created_at BETWEEN ? AND ?" + pf, a, b);
            long ticket = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='TICKET' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), a, b);
            long card = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='DRINK_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + (playerId == null ? "" : " AND l.player_id=" + playerId), a, b);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("period", d.toString()); r.put("receiptsCent", recharge + direct); r.put("rechargeReceiptsCent", recharge); r.put("directReceiptsCent", direct);
            r.put("cashRefundCent", refund); r.put("netReceiptsCent", recharge + direct - refund); r.put("consumptionCent", wallet + direct - refund);
            r.put("walletConsumptionCent", wallet); r.put("ticketConsumedCount", (double) ticket); r.put("cardConsumedCount", (double) card);
            rows.add(r);
        }
        return rows;
    }

    private List<Map<String, Object>> ticketConsumption(String a, String b, Long playerId) {
        String filter = playerId == null ? "" : " AND l.player_id=" + playerId;
        return jdbc.queryForList("SELECT l.item_id AS itemId,i.name AS itemName,i.item_type AS itemType," +
                "SUM(CASE WHEN l.change_qty<0 AND l.biz_type NOT IN ('ADJUST','EXPIRE') THEN -l.change_qty ELSE 0 END) AS consumedCount," +
                "SUM(CASE WHEN l.change_qty>0 AND l.biz_type='REFUND' THEN l.change_qty ELSE 0 END) AS refundCount," +
                "SUM(CASE WHEN l.change_qty<0 AND l.biz_type NOT IN ('ADJUST','EXPIRE') THEN -l.change_qty ELSE 0 END) - SUM(CASE WHEN l.change_qty>0 AND l.biz_type='REFUND' THEN l.change_qty ELSE 0 END) AS netCount " +
                "FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL " +
                "AND l.created_at BETWEEN ? AND ? AND i.item_type IN ('TICKET','DRINK_CARD')" + filter +
                " GROUP BY l.item_id,i.name,i.item_type HAVING consumedCount>0 ORDER BY consumedCount DESC", tid(), sid(), a, b);
    }

    private List<Map<String, Object>> rankings(String a, String b) {
        return jdbc.queryForList("SELECT p.sid,p.name AS playerName,COALESCE(SUM(w.amount_cent),0) AS consumptionCent " +
                "FROM as_wallet_log w JOIN as_player p ON p.id=w.player_id WHERE w.tenant_id=? AND w.store_id=? AND w.deleted_at IS NULL " +
                "AND w.direction=2 AND w.biz_type IN ('ORDER','BATTLE','REBUY') AND w.created_at BETWEEN ? AND ? " +
                "GROUP BY p.id,p.sid,p.name ORDER BY consumptionCent DESC LIMIT 50", tid(), sid(), a, b);
    }

    private List<Map<String, Object>> details(String a, String b, Long playerId) {
        String filter = playerId == null ? "" : " AND l.player_id=" + playerId;
        return jdbc.queryForList("SELECT l.id,p.sid,p.name AS playerName,i.name AS itemName,i.item_type AS itemType,l.change_qty AS quantity,l.biz_type AS bizType,l.remark,l.created_at AS createdAt " +
                "FROM as_item_log l JOIN as_player p ON p.id=l.player_id LEFT JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL " +
                "AND l.created_at BETWEEN ? AND ?" + filter + " ORDER BY l.id DESC LIMIT 200", tid(), sid(), a, b);
    }

    private Long playerId(String sid, String nickname) {
        if (sid != null && !sid.isBlank()) {
            List<Long> ids = jdbc.queryForList("SELECT id FROM as_player WHERE tenant_id=? AND store_id=? AND sid=? AND deleted_at IS NULL", Long.class, tid(), sid(), sid.trim());
            return ids.isEmpty() ? null : ids.get(0);
        }
        if (nickname != null && !nickname.isBlank()) {
            List<Long> ids = jdbc.queryForList("SELECT id FROM as_player WHERE tenant_id=? AND store_id=? AND name LIKE ? AND deleted_at IS NULL LIMIT 1", Long.class, tid(), sid(), "%" + nickname.trim() + "%");
            return ids.isEmpty() ? null : ids.get(0);
        }
        return null;
    }
    private LocalDate parse(String s) { try { return s == null || s.isBlank() ? null : LocalDate.parse(s); } catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "日期格式不正确"); } }
    private long tid() { return TenantContext.tenantId(); }
    private long sid() { return TenantContext.storeId(); }
    private long sum(String sql, Object... args) {
        List<Object> all = new ArrayList<>();
        all.add(tid()); all.add(sid()); all.addAll(Arrays.asList(args));
        Long n = jdbc.queryForObject(sql, Long.class, all.toArray());
        return n == null ? 0 : n;
    }
}
