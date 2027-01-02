package com.somtop.modules.order.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class BusinessRecordExportService {
    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Map<String, String> KEYS = Map.of(
            "payment-records", "PAYMENT",
            "drink-card-consumption", "DRINK_CARD",
            "game-card-consumption", "GAME_CARD",
            "gift-redemptions", "GIFT");
    private static final Map<String, String> TITLES = Map.of(
            "payment-records", "付款记录",
            "drink-card-consumption", "酒卡消耗记录",
            "game-card-consumption", "游戏卡消耗记录",
            "gift-redemptions", "兑换记录");
    private final BusinessRecordService records;

    public BusinessRecordExportService(BusinessRecordService records) { this.records = records; }

    public boolean supports(String key) { return KEYS.containsKey(key); }
    public Set<String> keys() { return KEYS.keySet(); }

    public byte[] export(String key, LocalDate start, LocalDate end) {
        String type = KEYS.get(key);
        if (type == null) throw new BusinessException(ErrorCode.NOT_FOUND, "报表不存在");
        LocalDate s = start == null ? LocalDate.now(BEIJING).withDayOfMonth(1) : start;
        LocalDate e = end == null ? LocalDate.now(BEIJING) : end;
        if (e.isBefore(s)) throw new BusinessException(ErrorCode.BAD_REQUEST, "结束日期不能早于开始日期");
        List<Map<String, Object>> rows = records.all(type, s.toString(), e.toString());
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            List<List<Object>> values = new ArrayList<>();
            for (Map<String, Object> row : rows) values.add(row(key, row));
            writeTable(wb, wb.createSheet(TITLES.get(key)), headers(key), values);
            writeInfo(wb.createSheet("报表说明"), key, s, e, rows);
            wb.write(out);
            return out.toByteArray();
        } catch (BusinessException ex) { throw ex; }
        catch (Exception ex) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成经营记录报表失败"); }
    }

    private String[] headers(String key) {
        return switch (key) {
            case "payment-records" -> new String[]{"业务编号", "记录方向", "订单号", "玩家SID", "玩家昵称", "商品/内容", "支付方式", "状态", "订单金额(元)", "本次入账(元)", "本次退款(元)", "经手人", "发生时间", "备注"};
            case "drink-card-consumption" -> new String[]{"业务编号", "订单号", "玩家SID", "玩家昵称", "酒卡名称", "消耗数量(Units)", "折合酒卡(张)", "状态", "经手人", "消耗时间", "业务备注"};
            case "game-card-consumption" -> new String[]{"业务编号", "订单号", "玩家SID", "玩家昵称", "游戏卡名称", "消耗数量(张)", "状态", "经手人", "消耗时间", "业务备注"};
            case "gift-redemptions" -> new String[]{"业务编号", "玩家SID", "玩家昵称", "礼包名称", "实际兑换内容", "核销份数", "状态", "经手人", "兑换时间", "历史数据说明"};
            default -> throw new BusinessException(ErrorCode.NOT_FOUND, "报表不存在");
        };
    }

    private List<Object> row(String key, Map<String, Object> r) {
        List<Object> common = new ArrayList<>();
        Collections.addAll(common, n(r.get("businessNo")), direction(r), n(r.get("orderId")), n(r.get("playerSid")), n(r.get("playerName")));
        return switch (key) {
            case "payment-records" -> List.of(n(r.get("businessNo")), direction(r), n(r.get("orderId")), n(r.get("playerSid")), n(r.get("playerName")),
                    n(r.get("productSummary")), method(r.get("method")), n(r.get("statusText")), money(r.get("totalCent")), money(r.get("amountCent")),
                    money(refundCent(r)), operator(r), time(r.get("createdAt")), n(r.get("remark")));
            case "drink-card-consumption" -> List.of(n(r.get("businessNo")), n(r.get("orderId")), n(r.get("playerSid")), n(r.get("playerName")),
                    n(r.get("productSummary")), number(r.get("quantity")), number(r.get("quantity")) / 1000.0, n(r.get("statusText")), operator(r), time(r.get("createdAt")), n(r.get("remark")));
            case "game-card-consumption" -> List.of(n(r.get("businessNo")), n(r.get("orderId")), n(r.get("playerSid")), n(r.get("playerName")),
                    n(r.get("productSummary")), number(r.get("quantity")), n(r.get("statusText")), operator(r), time(r.get("createdAt")), n(r.get("remark")));
            case "gift-redemptions" -> List.of(n(r.get("businessNo")), n(r.get("playerSid")), n(r.get("playerName")), n(r.get("giftName")),
                    n(r.get("actualContent")), number(r.get("quantity")), n(r.get("statusText")), operator(r), time(r.get("createdAt")), n(r.get("historyNote")));
            default -> common;
        };
    }

    private void writeInfo(Sheet sheet, String key, LocalDate start, LocalDate end, List<Map<String, Object>> rows) {
        int line = 0;
        line = info(sheet, line, "报表名称", TITLES.get(key));
        line = info(sheet, line, "统计日期", start + " 至 " + end + "（北京时间，包含结束日全天）");
        line = info(sheet, line, "导出时间", LocalDateTime.now(BEIJING).format(TIME));
        line = info(sheet, line, "记录总数", rows.size());
        if ("payment-records".equals(key)) {
            line = info(sheet, line, "实际入账合计(元)", rows.stream().mapToDouble(r -> money(r.get("amountCent"))).sum());
            line = info(sheet, line, "实际退款合计(元)", rows.stream().mapToDouble(r -> money(refundCent(r))).sum());
            line = info(sheet, line, "统计口径", "订单实际收款与退款分别逐笔记录；待支付订单入账为 0。退款为负向入账，并单列退款金额。");
        } else if ("drink-card-consumption".equals(key)) {
            long units = rows.stream().mapToLong(r -> number(r.get("quantity"))).sum();
            line = info(sheet, line, "酒卡消耗合计(Units)", units);
            line = info(sheet, line, "折合酒卡(张)", units / 1000.0);
            line = info(sheet, line, "统计口径", "资产流水中的酒卡实际负向扣减；不含充值、发放、人工加卡和过期。");
        } else if ("game-card-consumption".equals(key)) {
            line = info(sheet, line, "游戏卡消耗合计(张)", rows.stream().mapToLong(r -> number(r.get("quantity"))).sum());
            line = info(sheet, line, "统计口径", "资产流水中的游戏卡实际负向扣减；不含发卡、充值、人工加卡和过期。");
        } else {
            line = info(sheet, line, "统计口径", "每个礼包凭证每次成功核销一行；普通礼包读取内容快照，自选礼包读取实际选择结果。历史快照缺失时在明细中注明。");
        }
        sheet.setColumnWidth(0, 6500);
        sheet.setColumnWidth(1, 24000);
    }

    private int info(Sheet sheet, int line, String key, Object value) {
        Row row = sheet.createRow(line);
        row.createCell(0).setCellValue(key);
        Cell cell = row.createCell(1);
        if (value instanceof Number n) cell.setCellValue(n.doubleValue());
        else cell.setCellValue(n(value));
        return line + 1;
    }

    private void writeTable(Workbook wb, Sheet sheet, String[] headers, List<List<Object>> rows) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont(); font.setBold(true); style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Row head = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = head.createCell(i); cell.setCellValue(headers[i]); cell.setCellStyle(style);
            sheet.setColumnWidth(i, Math.min(18000, Math.max(3500, headers[i].length() * 600)));
        }
        for (int r = 0; r < rows.size(); r++) {
            Row row = sheet.createRow(r + 1);
            for (int c = 0; c < headers.length; c++) {
                Object value = c < rows.get(r).size() ? rows.get(r).get(c) : "";
                Cell cell = row.createCell(c);
                if (value instanceof Number n) cell.setCellValue(n.doubleValue());
                else cell.setCellValue(n(value));
            }
        }
        sheet.createFreezePane(0, 1);
        sheet.setAutoFilter(new CellRangeAddress(0, Math.max(0, rows.size()), 0, headers.length - 1));
    }

    private String direction(Map<String, Object> r) {
        return switch (String.valueOf(r.get("direction"))) {
            case "REFUND" -> "退款";
            case "ORDER" -> "待支付/订单";
            default -> "收款";
        };
    }
    private String operator(Map<String, Object> r) {
        String name = n(r.get("operatorName")), username = n(r.get("operatorUsername"));
        if (!name.isBlank() && !username.isBlank() && !name.equals(username)) return name + "（" + username + "）";
        return !name.isBlank() ? name : !username.isBlank() ? username : "系统/历史未记录";
    }
    private String method(Object value) {
        String method = n(value);
        return switch (method) {
            case "POS_CARD" -> "POS 刷卡"; case "POS_QR" -> "POS 扫码"; case "CASH" -> "现金";
            case "TRANSFER" -> "转账"; case "BALANCE" -> "余额"; case "TICKET" -> "券卡";
            case "DEBT" -> "欠费"; case "COMP" -> "免单"; case "LAKALA" -> "拉卡拉"; case "MOCK" -> "模拟支付";
            case "" -> "—"; default -> method;
        };
    }
    private String time(Object value) {
        if (value == null) return "";
        if (value instanceof Timestamp t) return t.toLocalDateTime().format(TIME);
        if (value instanceof LocalDateTime t) return t.format(TIME);
        return String.valueOf(value).replace('T', ' ');
    }
    private long number(Object value) { return value instanceof Number n ? n.longValue() : 0; }
    private long refundCent(Map<String, Object> row) {
        return "REFUND".equals(String.valueOf(row.get("direction"))) ? Math.max(0, -number(row.get("amountCent"))) : 0;
    }
    private double money(Object value) { return number(value) / 100.0; }
    private String n(Object value) { return value == null ? "" : String.valueOf(value); }
}
