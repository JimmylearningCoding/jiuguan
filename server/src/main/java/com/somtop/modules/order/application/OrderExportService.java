package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.order.api.dto.OrderDtos.OrderDetailVO;
import com.somtop.modules.order.api.dto.OrderDtos.OrderItemVO;
import com.somtop.modules.order.api.dto.OrderDtos.OrderVO;
import com.somtop.modules.order.api.dto.OrderDtos.PageResponse;
import com.somtop.modules.payment.domain.PaymentEntity;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderExportService {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> MODES = Set.of("all", "open", "done");
    private final OrderService orders;
    private final ObjectMapper objectMapper;

    public OrderExportService(OrderService orders, ObjectMapper objectMapper) {
        this.orders = orders;
        this.objectMapper = objectMapper;
    }

    public byte[] export(String mode, Integer status, String keyword) {
        String normalized = mode == null || mode.isBlank() ? "all" : mode.trim().toLowerCase(Locale.ROOT);
        if (!MODES.contains(normalized)) throw new BusinessException(ErrorCode.BAD_REQUEST, "导出范围不正确");
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        List<OrderVO> list = loadOrders(normalized, status, kw);
        List<OrderDetailVO> details = new ArrayList<>(list.size());
        for (OrderVO order : list) details.add(orders.detail(order.id()));
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            List<Object[]> summary = new ArrayList<>();
            List<Object[]> lines = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                OrderVO o = list.get(i);
                OrderDetailVO detail = details.get(i);
                summary.add(summaryRow(o, detail));
                for (OrderItemVO item : detail.items()) lines.add(itemRow(o, item));
            }
            writeTable(wb, wb.createSheet("订单列表"), new String[]{
                    "订单ID", "玩家SID", "玩家昵称", "商品", "位置", "经手人", "经手人账号", "类型", "状态",
                    "下单时间", "完成时间", "支付方式", "实收金额(元)", "酒卡扣减(张)", "退款金额(元)", "备注"
            }, summary);
            writeTable(wb, wb.createSheet("订单明细"), new String[]{
                    "订单ID", "玩家SID", "玩家昵称", "商品名称", "规格/编码", "商品类型", "数量", "现金单价(元)",
                    "酒卡单价(张)", "位置", "经手人", "经手人账号", "类型", "状态", "下单时间", "备注"
            }, lines);
            writeInfo(wb, normalized, status, kw, list.size(), lines.size());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成订单明细失败");
        }
    }

    private List<OrderVO> loadOrders(String mode, Integer status, String keyword) {
        List<OrderVO> list = new ArrayList<>();
        Set<Integer> allowed = switch (mode) {
            case "open" -> Set.of(0, 1);
            case "done" -> Set.of(2);
            default -> Set.of(0, 1, 2, 3, 4);
        };
        if (status != null) {
            if (!allowed.contains(status)) return list;
            addStatus(list, status, keyword);
            return list;
        }
        if ("open".equals(mode)) {
            addStatus(list, 0, keyword);
            addStatus(list, 1, keyword);
            list.sort(Comparator.comparing(OrderVO::id).reversed());
        } else if ("done".equals(mode)) {
            addStatus(list, 2, keyword);
        } else {
            addStatus(list, null, keyword);
        }
        return list;
    }

    private void addStatus(List<OrderVO> out, Integer status, String keyword) {
        for (int page = 1; ; page++) {
            PageResponse response = orders.page(status, keyword, page, 100);
            out.addAll(response.rows());
            if (response.rows().isEmpty() || (long) page * 100 >= response.total()) break;
        }
    }

    private Object[] summaryRow(OrderVO o, OrderDetailVO detail) {
        return new Object[]{
                o.id(), o.sid(), o.playerName(), o.productSummary(), blank(o.deliveryPosition()),
                handlerName(o), handlerAccount(o), orderType(o), orderStatus(o),
                time(o.createdAt()), time(o.completedAt()), paymentSummary(o, detail.payments()),
                money(o.paidCent()), cardQty(o.drinkCardUnits()), money(o.refundedCent()), blank(o.remark())
        };
    }

    private Object[] itemRow(OrderVO o, OrderItemVO item) {
        JsonNode snapshot = snapshot(item);
        String name = text(snapshot, "name", "商品 #" + item.itemId());
        long cardUnits = snapshot.path("drinkCardUnits").asLong(0);
        Object cashPrice = item.unitPriceCent() != null && item.unitPriceCent() > 0 ? item.unitPriceCent() / 100.0 : "—";
        Object cardPrice = cardUnits > 0 ? cardUnits / 1000.0 : "—";
        return new Object[]{
                o.id(), o.sid(), o.playerName(), name, blank(text(snapshot, "skuCode", "")),
                itemType(text(snapshot, "itemType", "")), item.quantity() == null ? 0 : item.quantity(),
                cashPrice, cardPrice, blank(o.deliveryPosition()), handlerName(o), handlerAccount(o),
                orderType(o), orderStatus(o), time(o.createdAt()), blank(o.remark())
        };
    }

    private void writeInfo(Workbook wb, String mode, Integer status, String keyword, int orderCount, int lineCount) {
        Sheet sheet = wb.createSheet("报表说明");
        int r = 0;
        r = info(sheet, r, "报表名称", "吧台订单明细");
        r = info(sheet, r, "导出范围", switch (mode) {
            case "open" -> "待处理（待处理 + 配送中）";
            case "done" -> "已完成";
            default -> "全部订单";
        });
        if (status != null) r = info(sheet, r, "状态筛选", status(status));
        if (keyword != null) r = info(sheet, r, "订单关键词", keyword);
        r = info(sheet, r, "导出时间", LocalDateTime.now().format(TIME));
        r = info(sheet, r, "订单数量", orderCount);
        r = info(sheet, r, "明细行数", lineCount);
        r = info(sheet, r, "经手人口径", "记录员工创建订单/确认套餐/确认送达的员工；顾客 H5 下单在确认送达后记录经手人。未确认显示“待确认”。");
        r = info(sheet, r, "说明", "订单列表为每单一行；订单明细为每个商品行一行。支付方式为订单收款方式，酒卡扣减为订单使用的酒卡张数。");
        sheet.setColumnWidth(0, 4200);
        sheet.setColumnWidth(1, 16000);
    }

    private int info(Sheet sheet, int r, String key, Object value) {
        Row row = sheet.createRow(r);
        Cell k = row.createCell(0);
        k.setCellValue(key);
        CellStyle style = sheet.getWorkbook().createCellStyle();
        Font font = sheet.getWorkbook().createFont();
        font.setBold(true);
        style.setFont(font);
        k.setCellStyle(style);
        row.createCell(1).setCellValue(value == null ? "" : String.valueOf(value));
        return r + 1;
    }

    private void writeTable(Workbook wb, Sheet sheet, String[] headers, List<Object[]> rows) {
        CellStyle headStyle = wb.createCellStyle();
        Font headFont = wb.createFont();
        headFont.setBold(true);
        headStyle.setFont(headFont);
        headStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        headStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Row head = sheet.createRow(0);
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            Cell cell = head.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headStyle);
            widths[i] = Math.max(10, headers[i].length() * 2);
        }
        for (int r = 0; r < rows.size(); r++) {
            Row row = sheet.createRow(r + 1);
            for (int i = 0; i < headers.length; i++) {
                Object value = i < rows.get(r).length ? rows.get(r)[i] : "";
                Cell cell = row.createCell(i);
                if (value instanceof Number n) cell.setCellValue(n.doubleValue());
                else cell.setCellValue(value == null ? "" : String.valueOf(value));
                widths[i] = Math.max(widths[i], value == null ? 0 : String.valueOf(value).length() * 2);
            }
        }
        for (int i = 0; i < headers.length; i++) sheet.setColumnWidth(i, Math.min(18000, Math.max(3500, widths[i] * 250)));
        sheet.createFreezePane(0, 1);
        sheet.setAutoFilter(new CellRangeAddress(0, Math.max(0, rows.size()), 0, headers.length - 1));
    }

    private JsonNode snapshot(OrderItemVO item) {
        try {
            return objectMapper.readTree(item.snapshotJson() == null || item.snapshotJson().isBlank() ? "{}" : item.snapshotJson());
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    private String text(JsonNode node, String key, String fallback) {
        String value = node.path(key).asText("");
        return value == null || value.isBlank() || "null".equals(value) ? fallback : value;
    }

    private String orderType(OrderVO o) {
        return "PACKAGE_POS".equals(o.deliveryType()) ? "POS 机支付" : "PACKAGE_ONLINE".equals(o.deliveryType()) ? "在线支付" : "DRINK_CARD".equals(o.deliveryType()) ? "酒卡支付" : "其他订单";
    }

    private String orderStatus(OrderVO o) {
        if ("PACKAGE_ONLINE".equals(o.deliveryType()) && o.status() != null && o.status() == 0) return "待支付";
        return status(o.status());
    }

    private String status(Integer status) {
        return switch (status == null ? -1 : status) {
            case 0 -> "待处理";
            case 1 -> "配送中";
            case 2 -> "已完成";
            case 3 -> "已关闭";
            case 4 -> "已退款";
            default -> "—";
        };
    }

    private String paymentSummary(OrderVO o, List<PaymentEntity> payments) {
        if ("DRINK_CARD".equals(o.deliveryType())) return "酒卡支付";
        if (payments == null || payments.isEmpty()) return "—";
        return payments.stream().map(p -> method(p.method) + " ¥" + String.format(Locale.ROOT, "%.2f", cents(p.amountCent)))
                .collect(Collectors.joining(" / "));
    }

    private String method(String method) {
        return switch (method == null ? "" : method) {
            case "POS_CARD" -> "POS 刷卡";
            case "POS_QR" -> "POS 扫码";
            case "CASH" -> "现金";
            case "TRANSFER" -> "转账";
            case "BALANCE" -> "余额";
            case "TICKET" -> "券卡";
            case "DEBT" -> "欠费";
            case "COMP" -> "免单";
            case "LAKALA" -> "拉卡拉";
            case "MOCK" -> "模拟支付";
            default -> method == null ? "—" : method;
        };
    }

    private String itemType(String type) {
        return switch (type == null ? "" : type) {
            case "PRODUCT" -> "普通商品";
            case "PACKAGE" -> "套餐";
            case "GAME_CARD" -> "游戏卡";
            case "DRINK_CARD" -> "酒卡";
            default -> type == null ? "" : type;
        };
    }

    private String handlerName(OrderVO o) {
        if ("PACKAGE_ONLINE".equals(o.deliveryType())) return o.status() != null && o.status() == 2 ? "在线支付（系统）" : "待支付";
        if (o.handlerName() != null && !o.handlerName().isBlank()) return o.handlerName().trim();
        if (o.handlerUsername() != null && !o.handlerUsername().isBlank()) return o.handlerUsername().trim();
        if (o.handlerId() != null) return "员工#" + o.handlerId();
        return o.status() != null && o.status() == 2 ? "—" : "待确认";
    }

    private String handlerAccount(OrderVO o) {
        return o.handlerUsername() == null ? "" : o.handlerUsername().trim();
    }

    private String time(String value) {
        if (value == null || value.isBlank()) return "";
        String text = value.replace('T', ' ');
        return text.length() > 19 ? text.substring(0, 19) : text;
    }

    private String blank(String value) {
        return value == null ? "" : value;
    }

    private Object money(Long cents) {
        return cents == null ? 0.0 : cents / 100.0;
    }

    private Object cardQty(Long units) {
        return units == null || units <= 0 ? "—" : units / 1000.0;
    }

    private double cents(Long cents) {
        return cents == null ? 0.0 : cents / 100.0;
    }
}
