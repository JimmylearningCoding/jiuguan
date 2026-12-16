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
    private static final DateTimeFormatter SNAP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final JdbcTemplate jdbc;
    public BusinessDataService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> summary(String startRaw, String endRaw, String playerSid, String nickname) {
        LocalDate start = parse(startRaw), end = parse(endRaw);
        if (start == null) start = LocalDate.now().withDayOfMonth(1);
        if (end == null) end = LocalDate.now();
        if (end.isBefore(start)) throw new BusinessException(ErrorCode.BAD_REQUEST, "结束日期不能早于开始日期");
        String startAt = start + " 00:00:00", endAt = end + " 23:59:59";
        PlayerRef player = resolvePlayer(playerSid, nickname);
        Long playerId = player == null ? null : player.id();
        String pf = playerId == null ? "" : " AND player_id=" + playerId;
        long recharge = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_recharge WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long direct = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND biz_type='ORDER' AND method NOT IN ('BALANCE','TICKET','DEBT','COMP') AND paid_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long receipts = recharge + direct;
        long cashRefund = cashRefund(startAt, endAt, playerId);
        long netReceipts = receipts - cashRefund;
        long walletConsumption = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=2 AND biz_type IN ('ORDER','BATTLE','REBUY') AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long walletRefund = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type='REFUND' AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        long consumption = walletConsumption + direct - cashRefund - walletRefund;
        long manualPrincipal = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type IN ('ADJUST','DEBT_CLEAR') AND created_at BETWEEN ? AND ?" + pf, startAt, endAt);
        String itemFilter = playerId == null ? "" : " AND l.player_id=" + playerId;
        long gameCardConsumed = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='GAME_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + itemFilter, startAt, endAt);
        long gameCardRefund = sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty>0 AND i.item_type='GAME_CARD' AND l.biz_type IN ('REFUND','BATTLE_REFUND') AND l.created_at BETWEEN ? AND ?" + itemFilter, startAt, endAt);
        long drinkCardConsumed = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='DRINK_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + itemFilter, startAt, endAt);
        long drinkCardRefund = sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty>0 AND i.item_type='DRINK_CARD' AND l.biz_type='REFUND' AND l.created_at BETWEEN ? AND ?" + itemFilter, startAt, endAt);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("start", start.toString());
        out.put("end", end.toString());
        out.put("playerFilter", playerFilter(player));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("receiptsCent", receipts); summary.put("rechargeReceiptsCent", recharge); summary.put("directReceiptsCent", direct);
        summary.put("manualReceiptsCent", 0); summary.put("manualPrincipalCreditCent", manualPrincipal); summary.put("cashRefundCent", cashRefund);
        summary.put("directRefundCent", cashRefund); summary.put("netReceiptsCent", netReceipts); summary.put("consumptionCent", consumption);
        summary.put("walletConsumptionCent", walletConsumption); summary.put("principalConsumptionCent", walletConsumption); summary.put("bonusConsumptionCent", 0);
        summary.put("walletRefundCent", walletRefund); summary.put("principalRefundCent", walletRefund); summary.put("bonusRefundCent", 0);
        summary.put("gameCardConsumedCount", (double) gameCardConsumed); summary.put("gameCardRefundCount", (double) gameCardRefund);
        summary.put("gameCardNetCount", (double) (gameCardConsumed - gameCardRefund));
        summary.put("drinkCardConsumedUnits", (double) drinkCardConsumed); summary.put("drinkCardRefundUnits", (double) drinkCardRefund);
        summary.put("drinkCardNetUnits", (double) (drinkCardConsumed - drinkCardRefund));
        out.put("summary", summary);

        long principal = sum("SELECT COALESCE(SUM(principal_cent),0) FROM as_wallet WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" + pf);
        long bonus = sum("SELECT COALESCE(SUM(bonus_cent),0) FROM as_wallet WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" + pf);
        long debt = sum("SELECT COALESCE(SUM(amount_cent-paid_cent),0) FROM as_debt WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=0" + pf);
        List<Map<String, Object>> holdings = jdbc.queryForList("SELECT b.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,SUM(b.remaining) AS quantity FROM as_item_batch b JOIN it_item i ON i.id=b.item_id WHERE b.tenant_id=? AND b.store_id=? AND b.deleted_at IS NULL AND b.remaining>0 AND (b.expire_at IS NULL OR b.expire_at>NOW())" + (playerId == null ? "" : " AND b.player_id=" + playerId) + " GROUP BY b.item_id,i.name,i.item_type ORDER BY i.item_type,b.item_id", tid(), sid());
        long gameCardCount = holdings.stream().filter(h -> "GAME_CARD".equals(String.valueOf(h.get("itemType")))).mapToLong(h -> ((Number) h.get("quantity")).longValue()).sum();
        long drinkCardUnits = holdings.stream().filter(h -> "DRINK_CARD".equals(String.valueOf(h.get("itemType")))).mapToLong(h -> ((Number) h.get("quantity")).longValue()).sum();
        long gifts = sum("SELECT COUNT(1) FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=0" + pf);
        Map<String, Object> assets = new LinkedHashMap<>();
        assets.put("principalCent", principal); assets.put("bonusCent", bonus); assets.put("availableCent", principal + bonus);
        assets.put("gameCardCount", (double) gameCardCount); assets.put("drinkCardUnits", (double) drinkCardUnits);
        assets.put("holdings", holdings);
        assets.put("debtCent", debt); assets.put("storedBottleCount", (double) gifts); assets.put("snapshotTime", LocalDateTime.now().format(SNAP));
        out.put("currentAssets", assets);
        out.put("trend", trend(start, end, playerId));
        out.put("assetConsumption", assetConsumption(startAt, endAt, playerId));
        out.put("rankings", rankings(startAt, endAt, playerId));
        out.put("fundDetails", fundDetails(startAt, endAt, playerId));
        out.put("details", details(startAt, endAt, playerId));
        out.put("rules", List.of(
                "游戏卡用于比赛入场、报名、Rebuy、Add-on；酒卡用于饮品兑换，1000 Units = 1 张酒卡。",
                "实收仅包含系统确认的充值与直接付款，余额、游戏卡、酒卡消费不重复计入。",
                "消费金额为直接付款与钱包消费扣除退款；充值不算消费，游戏卡/酒卡只统计数量或 Units。",
                "退款按成功时间冲减期间；当前资产为查询时快照，不受日期回溯。",
                "使用北京时间自然日，跨期退款可能使当期净额为负。",
                "旧 TICKET 券类型不再归入游戏卡或酒卡统计。"));
        out.put("warnings", List.of());
        return out;
    }

    private long cashRefund(String startAt, String endAt, Long playerId) {
        String sql = "SELECT COALESCE(SUM(r.amount_cent),0) FROM pm_refund r" +
                (playerId == null ? "" : " JOIN pm_payment p ON p.id=r.payment_id") +
                " WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL AND r.status=1 AND r.method IN ('CASH','POS_CARD','POS_QR','TRANSFER') AND r.refunded_at BETWEEN ? AND ?" +
                (playerId == null ? "" : " AND p.player_id=" + playerId);
        return sum(sql, startAt, endAt);
    }

    private PlayerRef resolvePlayer(String sid, String nickname) {
        if (sid != null && !sid.isBlank()) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,sid,name FROM as_player WHERE tenant_id=? AND store_id=? AND sid=? AND deleted_at IS NULL LIMIT 1", tid(), sid(), sid.trim());
            if (rows.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "未找到玩家 SID：" + sid.trim());
            return toPlayer(rows.get(0));
        }
        if (nickname != null && !nickname.isBlank()) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,sid,name FROM as_player WHERE tenant_id=? AND store_id=? AND name LIKE ? AND deleted_at IS NULL ORDER BY id LIMIT 1", tid(), sid(), "%" + nickname.trim() + "%");
            if (rows.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "未找到昵称匹配的玩家：" + nickname.trim());
            return toPlayer(rows.get(0));
        }
        return null;
    }

    private PlayerRef toPlayer(Map<String, Object> row) {
        return new PlayerRef(((Number) row.get("id")).longValue(), Objects.toString(row.get("sid"), ""), Objects.toString(row.get("name"), ""));
    }

    private Map<String, Object> playerFilter(PlayerRef player) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("mode", player == null ? "ALL" : "PLAYER");
        f.put("playerId", player == null ? null : player.id());
        f.put("sid", player == null ? null : player.sid());
        f.put("nickname", player == null ? null : player.name());
        return f;
    }

    private List<Map<String, Object>> trend(LocalDate start, LocalDate end, Long playerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String pf = playerId == null ? "" : " AND player_id=" + playerId;
        String itemFilter = playerId == null ? "" : " AND l.player_id=" + playerId;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            String a = d + " 00:00:00", b = d + " 23:59:59";
            long recharge = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_recharge WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at BETWEEN ? AND ?" + pf, a, b);
            long direct = sum("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND biz_type='ORDER' AND method NOT IN ('BALANCE','TICKET','DEBT','COMP') AND paid_at BETWEEN ? AND ?" + pf, a, b);
            long refund = cashRefund(a, b, playerId);
            long wallet = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=2 AND biz_type IN ('ORDER','BATTLE','REBUY') AND created_at BETWEEN ? AND ?" + pf, a, b);
            long walletRefund = sum("SELECT COALESCE(SUM(amount_cent),0) FROM as_wallet_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type='REFUND' AND created_at BETWEEN ? AND ?" + pf, a, b);
            long gameCard = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='GAME_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + itemFilter, a, b);
            long drinkCard = -sum("SELECT COALESCE(SUM(l.change_qty),0) FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.change_qty<0 AND i.item_type='DRINK_CARD' AND l.biz_type NOT IN ('ADJUST','EXPIRE') AND l.created_at BETWEEN ? AND ?" + itemFilter, a, b);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("period", d.toString()); r.put("receiptsCent", recharge + direct); r.put("rechargeReceiptsCent", recharge); r.put("directReceiptsCent", direct);
            r.put("cashRefundCent", refund); r.put("netReceiptsCent", recharge + direct - refund); r.put("consumptionCent", wallet + direct - refund - walletRefund);
            r.put("walletConsumptionCent", wallet); r.put("walletRefundCent", walletRefund);
            r.put("gameCardConsumedCount", (double) gameCard); r.put("drinkCardConsumedUnits", (double) drinkCard);
            rows.add(r);
        }
        return rows;
    }

    private List<Map<String, Object>> assetConsumption(String a, String b, Long playerId) {
        String filter = playerId == null ? "" : " AND l.player_id=" + playerId;
        return jdbc.queryForList("SELECT l.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,i.unit AS unit," +
                "SUM(CASE WHEN l.change_qty<0 AND l.biz_type NOT IN ('ADJUST','EXPIRE') THEN -l.change_qty ELSE 0 END) AS consumedQuantity," +
                "SUM(CASE WHEN l.change_qty>0 AND (l.biz_type='REFUND' OR (i.item_type='GAME_CARD' AND l.biz_type='BATTLE_REFUND')) THEN l.change_qty ELSE 0 END) AS refundQuantity," +
                "SUM(CASE WHEN l.change_qty<0 AND l.biz_type NOT IN ('ADJUST','EXPIRE') THEN -l.change_qty ELSE 0 END) - " +
                "SUM(CASE WHEN l.change_qty>0 AND (l.biz_type='REFUND' OR (i.item_type='GAME_CARD' AND l.biz_type='BATTLE_REFUND')) THEN l.change_qty ELSE 0 END) AS netQuantity " +
                "FROM as_item_log l JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL " +
                "AND l.created_at BETWEEN ? AND ? AND i.item_type IN ('GAME_CARD','DRINK_CARD')" + filter +
                " GROUP BY l.item_id,i.name,i.item_type,i.unit HAVING consumedQuantity>0 ORDER BY consumedQuantity DESC", tid(), sid(), a, b);
    }

    private List<Map<String, Object>> rankings(String a, String b, Long playerId) {
        Map<Long, Long> scores = new HashMap<>();
        String paymentFilter = playerId == null ? "" : " AND player_id=" + playerId;
        String refundFilter = playerId == null ? "" : " AND p.player_id=" + playerId;
        String walletFilter = playerId == null ? "" : " AND player_id=" + playerId;
        addScores(scores, jdbc.queryForList(
                "SELECT player_id AS playerId,COALESCE(SUM(amount_cent),0) AS amountCent FROM pm_payment " +
                "WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND status=1 AND biz_type='ORDER' " +
                "AND method NOT IN ('BALANCE','TICKET','DEBT','COMP') AND paid_at BETWEEN ? AND ?" + paymentFilter +
                " GROUP BY player_id", tid(), sid(), a, b), 1);
        addScores(scores, jdbc.queryForList(
                "SELECT player_id AS playerId,COALESCE(SUM(amount_cent),0) AS amountCent FROM as_wallet_log " +
                "WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=2 AND biz_type IN ('ORDER','BATTLE','REBUY') " +
                "AND created_at BETWEEN ? AND ?" + walletFilter + " GROUP BY player_id", tid(), sid(), a, b), 1);
        addScores(scores, jdbc.queryForList(
                "SELECT p.player_id AS playerId,COALESCE(SUM(r.amount_cent),0) AS amountCent FROM pm_refund r JOIN pm_payment p ON p.id=r.payment_id " +
                "WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL AND r.status=1 " +
                "AND r.method IN ('CASH','POS_CARD','POS_QR','TRANSFER') AND r.refunded_at BETWEEN ? AND ?" + refundFilter +
                " GROUP BY p.player_id", tid(), sid(), a, b), -1);
        addScores(scores, jdbc.queryForList(
                "SELECT player_id AS playerId,COALESCE(SUM(amount_cent),0) AS amountCent FROM as_wallet_log " +
                "WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND direction=1 AND biz_type='REFUND' " +
                "AND created_at BETWEEN ? AND ?" + walletFilter + " GROUP BY player_id", tid(), sid(), a, b), -1);

        Map<Long, Map<String, Object>> players = new HashMap<>();
        List<Map<String, Object>> playerRows = jdbc.queryForList(
                "SELECT id,sid,name FROM as_player WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" +
                (playerId == null ? "" : " AND id=" + playerId), tid(), sid());
        for (Map<String, Object> row : playerRows) {
            players.put(((Number) row.get("id")).longValue(), row);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        scores.entrySet().stream()
                .filter(e -> e.getValue() != 0)
                .sorted((x, y) -> Long.compare(y.getValue(), x.getValue()))
                .limit(50)
                .forEach(e -> {
                    Map<String, Object> player = players.get(e.getKey());
                    if (player == null) return;
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("sid", player.get("sid"));
                    r.put("playerName", player.get("name"));
                    r.put("consumptionCent", e.getValue());
                    result.add(r);
                });
        return result;
    }

    private void addScores(Map<Long, Long> scores, List<Map<String, Object>> rows, int sign) {
        for (Map<String, Object> row : rows) {
            Object pid = row.get("playerId");
            Object amount = row.get("amountCent");
            if (pid == null || amount == null) continue;
            scores.merge(((Number) pid).longValue(), sign * ((Number) amount).longValue(), Long::sum);
        }
    }

    private List<Map<String, Object>> fundDetails(String a, String b, Long playerId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String rechargeFilter = playerId == null ? "" : " AND r.player_id=" + playerId;
        String paymentFilter = playerId == null ? "" : " AND pay.player_id=" + playerId;
        String refundFilter = playerId == null ? "" : " AND pay.player_id=" + playerId;
        rows.addAll(jdbc.queryForList(
                "SELECT CONCAT('recharge-',r.id) AS id,'RECHARGE' AS bizType,CAST(r.id AS CHAR) AS bizId," +
                "r.player_id AS playerId,p.sid,p.name AS playerName,r.method,r.amount_cent AS amountCent," +
                "r.bonus_cent AS bonusCent,1 AS status,'充值' AS remark,r.created_at AS createdAt " +
                "FROM pm_recharge r JOIN as_player p ON p.id=r.player_id AND p.tenant_id=r.tenant_id AND p.store_id=r.store_id " +
                "WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL AND r.created_at BETWEEN ? AND ?" + rechargeFilter,
                tid(), sid(), a, b));
        rows.addAll(jdbc.queryForList(
                "SELECT CONCAT('payment-',pay.id) AS id,'PAYMENT' AS bizType,pay.biz_id AS bizId," +
                "pay.player_id AS playerId,p.sid,p.name AS playerName,pay.method,pay.amount_cent AS amountCent," +
                "NULL AS bonusCent,pay.status,pay.remark,COALESCE(pay.paid_at,pay.created_at) AS createdAt " +
                "FROM pm_payment pay JOIN as_player p ON p.id=pay.player_id AND p.tenant_id=pay.tenant_id AND p.store_id=pay.store_id " +
                "WHERE pay.tenant_id=? AND pay.store_id=? AND pay.deleted_at IS NULL " +
                "AND COALESCE(pay.paid_at,pay.created_at) BETWEEN ? AND ?" + paymentFilter,
                tid(), sid(), a, b));
        rows.addAll(jdbc.queryForList(
                "SELECT CONCAT('refund-',r.id) AS id,'REFUND' AS bizType,r.order_id AS bizId," +
                "pay.player_id AS playerId,p.sid,p.name AS playerName,r.method,r.amount_cent AS amountCent," +
                "NULL AS bonusCent,r.status,r.reason AS remark,r.refunded_at AS createdAt " +
                "FROM pm_refund r JOIN pm_payment pay ON pay.id=r.payment_id " +
                "JOIN as_player p ON p.id=pay.player_id AND p.tenant_id=pay.tenant_id AND p.store_id=pay.store_id " +
                "WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL AND r.status=1 " +
                "AND r.refunded_at BETWEEN ? AND ?" + refundFilter,
                tid(), sid(), a, b));
        rows.sort((x, y) -> String.valueOf(y.get("createdAt")).compareTo(String.valueOf(x.get("createdAt"))));
        return rows.size() > 200 ? new ArrayList<>(rows.subList(0, 200)) : rows;
    }

    private List<Map<String, Object>> details(String a, String b, Long playerId) {
        String filter = playerId == null ? "" : " AND l.player_id=" + playerId;
        return jdbc.queryForList("SELECT l.id,p.sid,p.name AS playerName,i.name AS itemName,i.item_type AS itemType,l.change_qty AS quantity,l.biz_type AS bizType,l.remark,l.created_at AS createdAt " +
                "FROM as_item_log l JOIN as_player p ON p.id=l.player_id LEFT JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL " +
                "AND l.created_at BETWEEN ? AND ?" + filter + " ORDER BY l.id DESC LIMIT 200", tid(), sid(), a, b);
    }

    private record PlayerRef(Long id, String sid, String name) {}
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
