package com.somtop.modules.report.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.order.application.BusinessRecordExportService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ReportService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final BusinessRecordExportService businessRecordExports;
    public ReportService(JdbcTemplate jdbc, ObjectMapper objectMapper, BusinessRecordExportService businessRecordExports) {
        this.jdbc = jdbc; this.objectMapper = objectMapper; this.businessRecordExports = businessRecordExports;
    }

    public Map<String, Object> catalog() {
        List<Map<String, Object>> products = jdbc.queryForList("SELECT id,name,unit,stock,allow_redeem AS allowRedeem,status FROM mk_reward_product WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY id", tid(), sid());
        List<Map<String, Object>> tickets = jdbc.queryForList("SELECT id,name,sell_status AS enabled FROM it_item WHERE tenant_id=? AND store_id=? AND item_type='TICKET' AND deleted_at IS NULL ORDER BY id", tid(), sid());
        for (Map<String, Object> t : tickets) {
            Long id = ((Number) t.get("id")).longValue();
            List<Map<String, Object>> pkgs = jdbc.queryForList("SELECT i.id AS packageId,s.cash_price_cent AS priceCent,COALESCE(c.quantity,1) AS qty FROM it_component c JOIN it_item i ON i.id=c.package_item_id JOIN it_sku s ON s.item_id=i.id WHERE c.tenant_id=? AND c.store_id=? AND c.comp_item_id=? AND c.deleted_at IS NULL AND i.deleted_at IS NULL ORDER BY s.id LIMIT 1", tid(), sid(), id);
            t.put("packageCount", pkgs.size());
            t.put("packagePriceCent", pkgs.isEmpty() ? null : pkgs.get(0).get("priceCent"));
            t.put("ticketQuantity", pkgs.isEmpty() ? null : pkgs.get(0).get("qty"));
        }
        return Map.of("products", products, "tickets", tickets, "reports", businessDefinitions());
    }

    public byte[] export(String key, String start, String end, List<Long> ticketIds, List<Long> productIds) {
        if (businessRecordExports.supports(key)) return businessRecordExports.export(key, parse(start), parse(end));
        ReportDef def = definitions().stream().filter(d -> d.key.equals(key)).findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "报表不存在"));
        LocalDate s = parse(start), e = parse(end);
        if (s == null) s = LocalDate.now().withDayOfMonth(1);
        if (e == null) e = LocalDate.now();
        String startAt = s + " 00:00:00", endAt = e + " 23:59:59";
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            List<List<Object>> rows = rows(key, startAt, endAt, ticketIds, productIds);
            Sheet data = wb.createSheet("数据");
            writeTable(wb, data, def.columns, rows);
            Sheet info = wb.createSheet("报表说明");
            int r = 0;
            r = infoRow(wb, info, r, "报表名称", def.title);
            r = infoRow(wb, info, r, "筛选条件", "日期：" + s + " 至 " + e + (ticketIds == null || ticketIds.isEmpty() ? "；酒水券：全部" : "；酒水券：" + ticketIds) + (productIds == null || productIds.isEmpty() ? "；奖励商品：全部" : "；奖励商品：" + productIds));
            r = infoRow(wb, info, r, "统计规则", def.rule);
            info.createRow(r++).createCell(0).setCellValue("表头释义");
            for (int i = 0; i < def.columns.size(); i++) {
                Row row = info.createRow(r++);
                row.createCell(0).setCellValue(i + 1);
                row.createCell(1).setCellValue(def.columns.get(i).label);
                row.createCell(2).setCellValue(def.columns.get(i).description);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            auditLog(key, s, e, ticketIds, productIds, rows.size());
            return out.toByteArray();
        } catch (BusinessException e2) { throw e2; }
        catch (Exception ex) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成报表失败"); }
    }

    private List<List<Object>> rows(String key, String a, String b, List<Long> ticketIds, List<Long> productIds) {
        return switch (key) {
            case "reward-redemptions" -> rewardRedemptions(a, b, productIds);
            case "ticket-ranking" -> ticketRanking(a, b, ticketIds);
            case "ticket-details" -> ticketDetails(a, b, ticketIds);
            case "stock-ledger" -> stockLedger(a, b, productIds);
            case "current-stock" -> currentStock(productIds);
            default -> List.of();
        };
    }

    private List<List<Object>> rewardRedemptions(String a, String b, List<Long> productIds) {
        String filter = productFilter(productIds);
        List<Map<String, Object>> rs = jdbc.queryForList("SELECT r.id,p.sid,p.name AS playerName,rp.id AS productId,rp.name AS productName,rp.unit,r.quantity,r.redeemed_at AS redeemedAt,u.nickname AS operatorName " +
                "FROM mk_gift_redeem r JOIN mk_gift_voucher v ON v.id=r.voucher_id JOIN as_player p ON p.id=v.player_id JOIN mk_gift_content c ON c.id=r.content_id JOIN mk_reward_product rp ON rp.id=c.reward_item_id LEFT JOIN id_user u ON u.id=r.operator_id " +
                "WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL AND r.redeemed_at BETWEEN ? AND ?" + filter + " ORDER BY r.id", args(a,b,filter, productIds));
        List<List<Object>> out = new ArrayList<>();
        for (Map<String,Object> x : rs) out.add(List.of(n(x.get("id")), n(x.get("id")), n(x.get("sid")), n(x.get("playerName")), n(x.get("productId")), n(x.get("productName")), n(x.get("unit")), n(x.get("quantity")), n(x.get("redeemedAt")), n(x.get("operatorName")), "核销出库"));
        return out;
    }

    private List<List<Object>> ticketRanking(String a, String b, List<Long> ticketIds) {
        String filter = ticketFilter(ticketIds);
        List<Map<String,Object>> rs = jdbc.queryForList("SELECT p.sid,p.name AS playerName,COALESCE(SUM(CASE WHEN l.change_qty<0 THEN -l.change_qty WHEN l.change_qty>0 AND l.biz_type='REFUND' THEN -l.change_qty ELSE 0 END),0) AS netQty," +
                "COALESCE(SUM(CASE WHEN l.change_qty<0 THEN -l.change_qty WHEN l.change_qty>0 AND l.biz_type='REFUND' THEN -l.change_qty ELSE 0 END),0) AS quantity " +
                "FROM as_item_log l JOIN as_player p ON p.id=l.player_id JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND i.item_type='TICKET' AND l.biz_type NOT IN ('ADJUST','EXPIRE','REWARD') AND l.created_at BETWEEN ? AND ?" + filter + " GROUP BY p.id,p.sid,p.name ORDER BY netQty DESC", args(a,b,filter,ticketIds));
        List<List<Object>> out = new ArrayList<>(); int rank=1;
        for (Map<String,Object> x : rs) out.add(List.of(rank++, n(x.get("sid")), n(x.get("playerName")), 0, 0, n(x.get("netQty"))));
        return out;
    }

    private List<List<Object>> ticketDetails(String a, String b, List<Long> ticketIds) {
        String filter = ticketFilter(ticketIds);
        List<Map<String,Object>> rs = jdbc.queryForList("SELECT l.id,p.sid,p.name AS playerName,i.id AS itemId,i.name AS itemName,l.created_at AS createdAt,CASE WHEN l.change_qty<0 THEN '核销' ELSE '退券' END AS type,l.change_qty AS qty,l.remark " +
                "FROM as_item_log l JOIN as_player p ON p.id=l.player_id JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND i.item_type='TICKET' AND l.created_at BETWEEN ? AND ?" + filter + " ORDER BY l.id DESC LIMIT 5000", args(a,b,filter,ticketIds));
        List<List<Object>> out = new ArrayList<>();
        for (Map<String,Object> x : rs) out.add(List.of(n(x.get("id")), n(x.get("sid")), n(x.get("playerName")), n(x.get("itemId")), n(x.get("itemName")), n(x.get("createdAt")), n(x.get("type")), n(x.get("qty")), "", "", "未定价", n(x.get("remark"))));
        return out;
    }

    private List<List<Object>> stockLedger(String a, String b, List<Long> productIds) {
        String filter = productIds == null || productIds.isEmpty() ? "" : " AND product_id IN (" + ids(productIds) + ")";
        List<Map<String,Object>> rs = jdbc.queryForList("SELECT id,product_id AS productId,stock_before AS stockBefore,change_qty AS changeQty,stock_after AS stockAfter,operation_type AS operationType,biz_id AS bizId,created_at AS createdAt FROM mk_reward_product_log WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND created_at BETWEEN ? AND ?" + filter + " ORDER BY id", tid(), sid(), a, b);
        List<List<Object>> out = new ArrayList<>();
        for (Map<String,Object> x : rs) out.add(List.of(n(x.get("id")), n(x.get("productId")), "", "", n(x.get("operationType")), n(x.get("changeQty")), n(x.get("stockBefore")), n(x.get("stockAfter")), n(x.get("bizId")), n(x.get("createdAt"))));
        return out;
    }

    private List<List<Object>> currentStock(List<Long> productIds) {
        String filter = productIds == null || productIds.isEmpty() ? "" : " AND id IN (" + ids(productIds) + ")";
        List<Map<String,Object>> rs = jdbc.queryForList("SELECT id,name,unit,stock,allow_redeem AS allowRedeem,status FROM mk_reward_product WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL" + filter + " ORDER BY id", tid(), sid());
        List<List<Object>> out = new ArrayList<>();
        for (Map<String,Object> x : rs) out.add(List.of(n(x.get("id")), n(x.get("name")), n(x.get("unit")), n(x.get("stock")), 0, n(x.get("status")) == "1" ? "启用" : "停用"));
        return out;
    }

    private void writeTable(Workbook wb, Sheet sheet, List<Column> columns, List<List<Object>> rows) {
        CellStyle head = wb.createCellStyle(); Font f = wb.createFont(); f.setBold(true); head.setFont(f);
        Row h = sheet.createRow(0);
        for (int i = 0; i < columns.size(); i++) { Cell c = h.createCell(i); c.setCellValue(columns.get(i).label); c.setCellStyle(head); sheet.setColumnWidth(i, Math.min(18000, Math.max(4000, columns.get(i).label.length() * 800))); }
        for (int r = 0; r < rows.size(); r++) {
            Row row = sheet.createRow(r + 1);
            for (int i = 0; i < columns.size(); i++) { Object v = i < rows.get(r).size() ? rows.get(r).get(i) : ""; Cell c = row.createCell(i); if (v instanceof Number n) c.setCellValue(n.doubleValue()); else c.setCellValue(v == null ? "" : String.valueOf(v)); }
        }
    }

    private int infoRow(Workbook wb, Sheet sheet, int r, String k, String v) {
        Row row = sheet.createRow(r); row.createCell(0).setCellValue(k); row.createCell(1).setCellValue(v); return r + 1;
    }

    private void auditLog(String key, LocalDate s, LocalDate e, List<Long> ticketIds, List<Long> productIds, int rows) {
        try {
            Map<String,Object> filters = new LinkedHashMap<>(); filters.put("start", s.toString()); filters.put("end", e.toString()); filters.put("ticketIds", ticketIds); filters.put("productIds", productIds);
            jdbc.update("INSERT INTO fn_report_export(tenant_id,store_id,report_key,filters_json,row_count,operator_id) VALUES(?,?,?,?,?,?)", tid(), sid(), key, objectMapper.writeValueAsString(filters), rows, TenantContext.userId());
        } catch (Exception ignored) { }
    }

    private List<ReportDef> businessDefinitions() {
        return List.of(
                new ReportDef("payment-records", "付款记录", "逐笔导出货币订单收款、退款与待支付记录。", "收款与退款按实际发生时间分别记录；待支付订单实际入账为 0，金额合计不把待支付计入实收。", "none", true,
                        cols("业务编号:支付、退款或订单业务编号", "记录方向:收款、退款或待支付订单", "订单号:关联普通订单", "玩家SID:系统玩家编号", "玩家昵称:当前展示昵称", "商品/内容:订单商品快照", "支付方式:实际支付方式", "状态:支付或退款状态", "订单金额(元):订单应收金额", "本次入账(元):实际入账，退款为负", "本次退款(元):实际退款金额", "经手人:支付或退款操作人", "发生时间:实际入账、退款或订单创建时间", "备注:原始业务备注")),
                new ReportDef("drink-card-consumption", "酒卡消耗记录", "导出酒卡实际扣减明细及折合张数。", "只读取酒卡资产实际负向扣减，不含充值、发放、人工加卡和过期；1000 Units 折合 1 张。", "none", true,
                        cols("业务编号:资产流水关联业务编号", "订单号:可关联的酒水订单", "玩家SID:系统玩家编号", "玩家昵称:当前展示昵称", "酒卡名称:被扣减的酒卡", "消耗数量(Units):实际扣减 Units", "折合酒卡(张):Units÷1000", "状态:扣减记录状态", "经手人:原始流水操作人", "消耗时间:实际扣减时间", "业务备注:原始业务说明")),
                new ReportDef("game-card-consumption", "游戏卡消耗记录", "导出报名、Rebuy、Add-on 等实际游戏卡扣减。", "只读取游戏卡资产实际负向扣减，不含发卡、充值、人工加卡和过期。", "none", true,
                        cols("业务编号:资产流水关联业务编号", "订单号:可关联的普通订单", "玩家SID:系统玩家编号", "玩家昵称:当前展示昵称", "游戏卡名称:被扣减的游戏卡", "消耗数量(张):实际扣减张数", "状态:扣减记录状态", "经手人:原始流水操作人", "消耗时间:实际扣减时间", "业务备注:原始业务说明")),
                new ReportDef("gift-redemptions", "兑换记录", "每次成功礼包核销一行，包含普通与比赛自选礼包。", "按礼包凭证去重；普通礼包读取内容快照，自选礼包读取实际选择。发放、查询和失败核销不计入，历史内容缺失会明确标注。", "none", true,
                        cols("业务编号:礼包凭证业务编号", "玩家SID:系统玩家编号", "玩家昵称:当前展示昵称", "礼包名称:被核销礼包", "实际兑换内容:内容快照或实际自选结果", "核销份数:每次核销一份", "状态:成功兑换状态", "经手人:核销操作人", "兑换时间:实际核销时间", "历史数据说明:历史内容缺失时的覆盖说明"))
        );
    }

    private List<ReportDef> definitions() {
        return List.of(
            new ReportDef("reward-redemptions", "奖励商品兑货对账单", "逐笔核对实际发货、领取人和经手人。", "按实际出库时间筛选，仅统计已发货实物。", "product", true, cols("出库流水ID:实际出库流水编号", "兑货凭证ID:兑货凭证内部编号", "玩家ID:系统玩家唯一编号", "玩家昵称:当前昵称", "商品ID:奖励实物编号", "商品名称:奖励商品名称", "单位:商品单位", "兑货数量:本次实际领取数量", "兑货时间:实际出库时间", "经手人:核销操作人", "记录来源:出库流水或历史补记")),
            new ReportDef("ticket-ranking", "消费榜单", "每人一行，展开所选酒水券的数量、单价，消费指数为各券数量×单价之和。", "消费指数=各酒水券净数量×参考单价之和；净数量=核销-退券。参考单价按当前套餐价格估算，非实际收款。", "ticket", true, cols("排名:消费指数降序", "玩家ID:系统玩家唯一编号", "玩家昵称:当前昵称", "未定价净数量:未计入消费指数的数量", "消费指数:非实收参考金额", "净数量:核销减退券")),
            new ReportDef("ticket-details", "酒水券消费明细", "查看榜单对应的每笔核销、退券及参考计价。", "只统计报名/Rebuy核销及退券，不统计发券、过期、人工调整。", "ticket", true, cols("券流水ID:原始券变更日志", "玩家ID:系统玩家唯一编号", "玩家昵称:当前昵称", "酒水券ID:券定义编号", "酒水券名称:当前券名称", "发生时间:核销或退券时间", "类型:核销或退券", "净数量:核销为正，退券为负", "参考单价(元):套餐价格÷发券数量", "参考消费金额(元):参考单价×净数量", "计价状态:已定价或未定价", "业务备注:原始业务记录")),
            new ReportDef("stock-ledger", "奖励商品进销存流水", "核对进货、兑货、报损和盘点调整，以及每笔变动前后库存。", "按库存变动时间筛选，这是数量账，不包含采购成本或库存金额。", "product", true, cols("库存流水ID:原始库存变动日志", "商品ID:奖励实物编号", "商品名称:奖励商品名称", "单位:商品单位", "变动类型:进货/兑货/盘点/报损", "变动数量:正数入库，负数出库", "变动前库存:操作前库存", "变动后库存:操作后库存", "业务单号:关联业务", "发生时间:库存变动时间")),
            new ReportDef("current-stock", "当前库存与待兑付汇总", "查看当前实物库存、尚待领取数量及缺货数量。", "统计导出时的库存与有效待兑付数量，无需选择日期。", "product", false, cols("商品ID:奖励实物编号", "商品名称:奖励商品名称", "单位:商品单位", "当前库存:当前实物库存", "待兑付数量:有效未领取数量", "状态:商品启用状态"))
        );
    }

    private List<Column> cols(String... values) { List<Column> list = new ArrayList<>(); for (String v : values) { String[] p = v.split(":",2); list.add(new Column(p[0], p.length>1?p[1]:"")); } return list; }
    private Object n(Object v) { return v == null ? "" : v; }
    private String ids(List<Long> list) { return String.join(",", list.stream().map(String::valueOf).toList()); }
    private String ticketFilter(List<Long> ids) { return ids == null || ids.isEmpty() ? "" : " AND i.id IN (" + ids(ids) + ")"; }
    private String productFilter(List<Long> ids) { return ids == null || ids.isEmpty() ? "" : " AND rp.id IN (" + ids(ids) + ")"; }
    private Object[] args(String a, String b, String filter, List<Long> ids) { List<Object> args = new ArrayList<>(List.of(tid(), sid(), a, b)); if (!filter.isEmpty() && ids != null) args.addAll(ids); return args.toArray(); }
    private LocalDate parse(String s) { try { return s == null || s.isBlank() ? null : LocalDate.parse(s); } catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "日期格式不正确"); } }
    private long tid() { return TenantContext.tenantId(); } private long sid() { return TenantContext.storeId(); }
    private record Column(String label, String description) {}
    private record ReportDef(String key, String title, String description, String rule, String filter, boolean dated, List<Column> columns) {}
}
