package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

/** Unified read model for payment, card-consumption and gift-redemption records. */
@Service
public class BusinessRecordService {
    public static final Set<String> TYPES = Set.of("PAYMENT", "DRINK_CARD", "GAME_CARD", "GIFT");
    private static final String PRODUCT_SQL = "(SELECT GROUP_CONCAT(CONCAT(COALESCE(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(oi.snapshot_json,'$.name')),'null'),CONCAT('商品 #',oi.item_id))," +
            "CASE WHEN oi.quantity>1 THEN CONCAT(' ×',oi.quantity) ELSE '' END) ORDER BY oi.id SEPARATOR '、') " +
            "FROM od_order_item oi WHERE oi.tenant_id=o.tenant_id AND oi.store_id=o.store_id AND oi.order_id=o.id AND oi.deleted_at IS NULL)";
    private static final String PAID_SQL = "(SELECT COALESCE(SUM(p2.amount_cent),0) FROM pm_payment p2 WHERE p2.tenant_id=o.tenant_id AND p2.store_id=o.store_id " +
            "AND p2.biz_type='ORDER' AND p2.biz_id=o.id AND p2.status IN (1,3) AND p2.deleted_at IS NULL)";
    private static final String REFUND_SQL = "(SELECT COALESCE(SUM(r2.amount_cent),0) FROM pm_refund r2 WHERE r2.tenant_id=o.tenant_id AND r2.store_id=o.store_id " +
            "AND r2.order_id=o.id AND r2.status=1 AND r2.deleted_at IS NULL)";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final MembershipMapper memberships;

    public BusinessRecordService(JdbcTemplate jdbc, ObjectMapper objectMapper, MembershipMapper memberships) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.memberships = memberships;
    }

    public Map<String, Object> page(String type, Integer status, String keyword, String from, String to, int page, int pageSize) {
        requireFullStoreAccess();
        String normalizedType = normalizeType(type);
        int p = Math.max(1, page), size = Math.min(500, Math.max(1, pageSize));
        Filter filter = new Filter(normalizedType, status, keyword, from, to);
        String filterSql = filter.sql();
        List<Object> args = new ArrayList<>(baseArgs());
        args.addAll(filter.args());
        String base = "FROM (" + unionSql() + ") x WHERE 1=1" + filterSql;
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + base, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((p - 1) * size);
        pageArgs.add(size);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT x.* " + base +
                " ORDER BY x.createdAt DESC,x.recordId DESC LIMIT ?,?", pageArgs.toArray());
        decorateGiftRows(rows);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rows", rows);
        result.put("total", total == null ? 0 : total);
        result.put("page", p);
        result.put("pageSize", size);
        return result;
    }

    public List<Map<String, Object>> all(String type, String from, String to) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int page = 1; ; page++) {
            Map<String, Object> response = page(type, null, null, from, to, page, 500);
            @SuppressWarnings("unchecked") List<Map<String, Object>> rows = (List<Map<String, Object>>) response.get("rows");
            result.addAll(rows);
            long total = ((Number) response.get("total")).longValue();
            if (rows.isEmpty() || result.size() >= total) return result;
            if (page >= 100) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "导出记录超过 50000 条，请缩小日期范围");
        }
    }

    public String normalizeType(String type) {
        String value = type == null || type.isBlank() || "all".equalsIgnoreCase(type) ? "ALL" : type.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(value) && !TYPES.contains(value)) throw new BusinessException(ErrorCode.BAD_REQUEST, "记录类型不正确");
        return value;
    }

    private void requireFullStoreAccess() {
        if (!"dealer".equals(TenantContext.audience())) return;
        boolean manager = memberships.listByUser(TenantContext.tenantId(), TenantContext.userId()).stream()
                .anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId()) && Set.of("MANAGER", "OWNER").contains(r.roleKey));
        if (!manager) throw new BusinessException(ErrorCode.FORBIDDEN, "综合经营记录仅管理后台或本店店长可查");
    }

    private String unionSql() {
        String payment = "SELECT 'PAYMENT' AS recordType,CONCAT('PAY-',pay.id) AS recordId," +
                "CASE WHEN pay.biz_id REGEXP '^[0-9]+$' THEN CAST(pay.biz_id AS UNSIGNED) ELSE NULL END AS orderId," +
                "CONCAT('ORDER-',pay.biz_id) AS businessNo,p.sid AS playerSid,p.name AS playerName,COALESCE(" + PRODUCT_SQL + ",'订单收款') AS productSummary," +
                "o.delivery_type AS deliveryType,o.delivery_position AS deliveryPosition,o.status AS orderStatus," +
                "CASE pay.status WHEN 0 THEN 0 WHEN 1 THEN 2 WHEN 2 THEN 3 ELSE 4 END AS status," +
                "CASE pay.status WHEN 0 THEN '待确认' WHEN 1 THEN '已收款' WHEN 2 THEN '已作废' ELSE '已退款' END AS statusText," +
                "'PAYMENT' AS direction,pay.method,o.total_cent AS totalCent," +
                "CASE WHEN pay.status IN (1,3) THEN pay.amount_cent ELSE 0 END AS amountCent," + PAID_SQL + " AS paidCent," + REFUND_SQL + " AS refundedCent," +
                "NULL AS quantity,'' AS unit,u.nickname AS operatorName,u.username AS operatorUsername,COALESCE(pay.paid_at,pay.created_at) AS createdAt," +
                "pay.remark,NULL AS snapshotJson,NULL AS selectedJson,NULL AS giftName " +
                "FROM pm_payment pay JOIN as_player p ON p.id=pay.player_id AND p.tenant_id=pay.tenant_id AND p.store_id=pay.store_id " +
                "LEFT JOIN od_order o ON o.tenant_id=pay.tenant_id AND o.store_id=pay.store_id AND o.id=CAST(pay.biz_id AS UNSIGNED) " +
                "LEFT JOIN id_user u ON u.id=pay.operator_id AND u.tenant_id=pay.tenant_id " +
                "WHERE pay.tenant_id=? AND pay.store_id=? AND pay.biz_type='ORDER' AND pay.deleted_at IS NULL";
        String refund = "SELECT 'PAYMENT',CONCAT('REFUND-',r.id),r.order_id,CONCAT('ORDER-',r.order_id),p.sid,p.name,COALESCE(" + PRODUCT_SQL + ",'订单退款')," +
                "o.delivery_type,o.delivery_position,o.status,CASE r.status WHEN 0 THEN 0 WHEN 1 THEN 4 ELSE 3 END," +
                "CASE r.status WHEN 0 THEN '待退款' WHEN 1 THEN '已退款' ELSE '已作废' END,'REFUND',r.method,o.total_cent," +
                "CASE WHEN r.status=1 THEN -r.amount_cent ELSE 0 END," + PAID_SQL + "," + REFUND_SQL + ",NULL,'',u.nickname,u.username," +
                "COALESCE(r.refunded_at,r.created_at),r.reason,NULL,NULL,NULL " +
                "FROM pm_refund r JOIN od_order o ON o.tenant_id=r.tenant_id AND o.store_id=r.store_id AND o.id=r.order_id " +
                "JOIN as_player p ON p.id=o.player_id AND p.tenant_id=o.tenant_id AND p.store_id=o.store_id " +
                "LEFT JOIN id_user u ON u.id=r.operator_id AND u.tenant_id=r.tenant_id " +
                "WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL";
        String pending = "SELECT 'PAYMENT',CONCAT('ORDER-',o.id),o.id,CONCAT('ORDER-',o.id),p.sid,p.name,COALESCE(" + PRODUCT_SQL + ",'货币订单')," +
                "o.delivery_type,o.delivery_position,o.status,o.status," +
                "CASE WHEN o.delivery_type='PACKAGE_ONLINE' AND o.status=0 THEN '待支付' " +
                "WHEN o.status=0 THEN '待处理' WHEN o.status=1 THEN '配送中' WHEN o.status=2 THEN '已完成' WHEN o.status=3 THEN '已关闭' ELSE '已退款' END," +
                "'ORDER',NULL,o.total_cent,0," + PAID_SQL + "," + REFUND_SQL + ",NULL,'',hu.nickname,hu.username,o.created_at,o.remark,NULL,NULL,NULL " +
                "FROM od_order o JOIN as_player p ON p.id=o.player_id AND p.tenant_id=o.tenant_id AND p.store_id=o.store_id " +
                "LEFT JOIN id_user hu ON hu.id=o.handler_id AND hu.tenant_id=o.tenant_id " +
                "WHERE o.tenant_id=? AND o.store_id=? AND o.deleted_at IS NULL AND (o.delivery_type IS NULL OR o.delivery_type<>'DRINK_CARD') " +
                "AND NOT EXISTS (SELECT 1 FROM pm_payment pay WHERE pay.tenant_id=? AND pay.store_id=? AND pay.biz_type='ORDER' " +
                "AND pay.biz_id=o.id AND pay.deleted_at IS NULL)";
        String drink = consumptionSql("DRINK_CARD");
        String game = consumptionSql("GAME_CARD");
        String gift = "SELECT 'GIFT',CONCAT('GIFT-',v.id),NULL,CONCAT('VOUCHER-',v.id),p.sid,p.name,g.name,NULL,NULL,NULL,2,'已兑换','REDEEM',NULL," +
                "0,0,0,0,1,g.unit,u.nickname,u.username,r.redeemedAt,v.source_biz_id,v.content_snapshot_json,v.selected_json,g.name " +
                "FROM (SELECT tenant_id,store_id,voucher_id,MAX(redeemed_at) AS redeemedAt,MAX(operator_id) AS operatorId " +
                "FROM mk_gift_redeem WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL GROUP BY tenant_id,store_id,voucher_id) r " +
                "JOIN mk_gift_voucher v ON v.tenant_id=r.tenant_id AND v.store_id=r.store_id AND v.id=r.voucher_id " +
                "JOIN mk_gift g ON g.tenant_id=v.tenant_id AND g.store_id=v.store_id AND g.id=v.gift_id " +
                "JOIN as_player p ON p.tenant_id=v.tenant_id AND p.store_id=v.store_id AND p.id=v.player_id " +
                "LEFT JOIN id_user u ON u.tenant_id=r.tenant_id AND u.id=r.operatorId";
        return payment + " UNION ALL " + refund + " UNION ALL " + pending + " UNION ALL " + drink + " UNION ALL " + game + " UNION ALL " + gift;
    }

    private String consumptionSql(String itemType) {
        return "SELECT '" + itemType + "',CONCAT('ITEM-',l.id)," +
                "CASE WHEN l.biz_id REGEXP '^ORDER-[0-9]+$' THEN CAST(SUBSTRING(l.biz_id,7) AS UNSIGNED) ELSE NULL END," +
                "COALESCE(l.biz_id,CONCAT('ITEM-',l.id)),p.sid,p.name,i.name,o.delivery_type,o.delivery_position,o.status,2,'已扣减','CONSUME',NULL," +
                "0,0,0,0,-l.change_qty,i.unit,u.nickname,u.username,l.created_at,l.remark,NULL,NULL,NULL " +
                "FROM as_item_log l JOIN it_item i ON i.tenant_id=l.tenant_id AND i.store_id=l.store_id AND i.id=l.item_id " +
                "JOIN as_player p ON p.tenant_id=l.tenant_id AND p.store_id=l.store_id AND p.id=l.player_id " +
                "LEFT JOIN od_order o ON o.tenant_id=l.tenant_id AND o.store_id=l.store_id AND o.id=CAST(SUBSTRING(l.biz_id,7) AS UNSIGNED) " +
                "LEFT JOIN id_user u ON u.tenant_id=l.tenant_id AND u.id=l.operator_id " +
                "WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND i.item_type='" + itemType + "' " +
                "AND l.change_qty<0 AND l.biz_type NOT IN ('ADJUST','EXPIRE')";
    }

    private List<Object> baseArgs() {
        List<Object> args = new ArrayList<>();
        for (int i = 0; i < 7; i++) args.addAll(List.of(TenantContext.tenantId(), TenantContext.storeId()));
        return args;
    }

    private void decorateGiftRows(List<Map<String, Object>> rows) {
        if (rows.stream().noneMatch(r -> "GIFT".equals(r.get("recordType")))) return;
        Map<Long, Map<String, Object>> items = new HashMap<>(), products = new HashMap<>();
        jdbc.queryForList("SELECT id,name,unit,item_type AS itemType FROM it_item WHERE tenant_id=? AND store_id=?",
                TenantContext.tenantId(), TenantContext.storeId()).forEach(r -> items.put(((Number) r.get("id")).longValue(), r));
        jdbc.queryForList("SELECT id,name,unit FROM mk_reward_product WHERE tenant_id=? AND store_id=?",
                TenantContext.tenantId(), TenantContext.storeId()).forEach(r -> products.put(((Number) r.get("id")).longValue(), r));
        for (Map<String, Object> row : rows) {
            if (!"GIFT".equals(row.get("recordType"))) continue;
            Object selectedValue = row.remove("selectedJson"), snapshotValue = row.remove("snapshotJson");
            List<String> selected = stringArray(selectedValue);
            if (!selected.isEmpty()) {
                row.put("actualContent", String.join("、", selected));
                row.put("historyNote", "");
                continue;
            }
            List<String> contents = new ArrayList<>();
            try {
                JsonNode snapshot = snapshotValue == null ? null : objectMapper.readTree(String.valueOf(snapshotValue));
                if (snapshot != null && snapshot.isArray()) {
                    for (JsonNode c : snapshot) {
                        long itemId = c.path("rewardItemId").asLong(0);
                        long quantity = c.path("quantity").asLong(1);
                        String type = c.path("rewardType").asText("");
                        Map<String, Object> definition = ("PHYSICAL".equals(type) || "PRODUCT".equals(type)) ? products.get(itemId) : items.get(itemId);
                        String name = definition == null ? "物品 #" + itemId : String.valueOf(definition.get("name"));
                        String unit = definition == null || definition.get("unit") == null ? "件" : String.valueOf(definition.get("unit"));
                        if ("DRINK_CARD".equals(type)) contents.add(name + " × " + quantity + " Units（" + cardQuantity(quantity) + " 张）");
                        else if ("GAME_CARD".equals(type)) contents.add(name + " × " + quantity + " 张");
                        else contents.add(name + " × " + quantity + " " + unit);
                    }
                }
            } catch (Exception ignored) { /* The note below makes missing historical snapshots explicit. */ }
            row.put("actualContent", contents.isEmpty() ? "历史内容未完整留存" : String.join("、", contents));
            row.put("historyNote", contents.isEmpty() ? "历史内容快照及自选结果缺失，仅可确认礼包和核销事实" : "");
        }
    }

    private List<String> stringArray(Object value) {
        if (value == null) return List.of();
        try {
            JsonNode node = objectMapper.readTree(String.valueOf(value));
            if (!node.isArray()) return List.of();
            List<String> result = new ArrayList<>();
            node.forEach(n -> result.add(n.asText()));
            return result;
        } catch (Exception e) { return List.of(); }
    }

    private String cardQuantity(long units) {
        return String.format(Locale.ROOT, "%.3f", units / 1000.0).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static final class Filter {
        private final List<Object> args = new ArrayList<>();
        private final String sql;
        private Filter(String type, Integer status, String keyword, String from, String to) {
            StringBuilder sql = new StringBuilder();
            if (!"ALL".equals(type)) { sql.append(" AND x.recordType=?"); args.add(type); }
            if (status != null) { sql.append(" AND x.status=?"); args.add(status); }
            if (keyword != null && !keyword.isBlank()) {
                sql.append(" AND (x.recordId LIKE ? OR x.businessNo LIKE ? OR CAST(x.orderId AS CHAR) LIKE ? OR x.playerSid LIKE ? " +
                        "OR x.playerName LIKE ? OR x.productSummary LIKE ? OR x.operatorName LIKE ?)");
                String value = "%" + keyword.trim() + "%";
                for (int i = 0; i < 7; i++) args.add(value);
            }
            if (from != null && !from.isBlank()) { sql.append(" AND x.createdAt>=?"); args.add(parse(from) + " 00:00:00"); }
            if (to != null && !to.isBlank()) { sql.append(" AND x.createdAt<?"); args.add(parse(to).plusDays(1) + " 00:00:00"); }
            this.sql = sql.toString();
        }
        private String sql() { return sql; }
        private List<Object> args() { return args; }
        private static LocalDate parse(String value) {
            try { return LocalDate.parse(value); }
            catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "日期格式须为 YYYY-MM-DD"); }
        }
    }
}
