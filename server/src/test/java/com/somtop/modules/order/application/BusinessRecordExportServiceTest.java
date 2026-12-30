package com.somtop.modules.order.application;

import com.somtop.common.exception.BusinessException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BusinessRecordExportServiceTest {
    private final BusinessRecordService records = mock(BusinessRecordService.class);
    private final BusinessRecordExportService service = new BusinessRecordExportService(records);
    private final LocalDate start = LocalDate.of(2026, 12, 1);
    private final LocalDate end = LocalDate.of(2026, 12, 31);

    @Test
    void paymentWorkbookUsesCurrentRefundInsteadOfRepeatingOrderTotal() throws Exception {
        Map<String, Object> payment = row("businessNo", "ORDER-1", "direction", "PAYMENT", "orderId", 1L,
                "playerSid", "P001", "playerName", "玩家", "productSummary", "套餐", "method", "POS_QR",
                "statusText", "已收款", "totalCent", 10000L, "amountCent", 10000L, "refundedCent", 3000L,
                "operatorName", "店长", "createdAt", "2026-12-20T10:00:00");
        Map<String, Object> refund = row("businessNo", "ORDER-1", "direction", "REFUND", "orderId", 1L,
                "playerSid", "P001", "playerName", "玩家", "productSummary", "套餐", "method", "POS_QR",
                "statusText", "已退款", "totalCent", 10000L, "amountCent", -3000L, "refundedCent", 3000L,
                "operatorName", "店长", "createdAt", "2026-12-21T10:00:00");
        when(records.all("PAYMENT", "2026-12-01", "2026-12-31")).thenReturn(List.of(payment, refund));

        try (XSSFWorkbook wb = workbook("payment-records")) {
            Sheet sheet = wb.getSheet("付款记录");
            assertEquals("本次退款(元)", sheet.getRow(0).getCell(10).getStringCellValue());
            assertEquals(0, sheet.getRow(1).getCell(10).getNumericCellValue());
            assertEquals(30, sheet.getRow(2).getCell(10).getNumericCellValue());
            Sheet info = wb.getSheet("报表说明");
            assertEquals(2, info.getRow(3).getCell(1).getNumericCellValue());
            assertEquals(70, info.getRow(4).getCell(1).getNumericCellValue());
            assertEquals(30, info.getRow(5).getCell(1).getNumericCellValue());
            assertTrue(info.getRow(1).getCell(1).getStringCellValue().contains("包含结束日全天"));
        }
    }

    @Test
    void cardWorkbooksContainChineseHeadersAndTotals() throws Exception {
        Map<String, Object> drink = row("businessNo", "ORDER-2", "orderId", 2L, "playerSid", "P001",
                "playerName", "玩家", "productSummary", "精酿", "quantity", 2500L, "statusText", "已扣减",
                "operatorName", "荷官", "createdAt", "2026-12-20T11:00:00");
        when(records.all("DRINK_CARD", "2026-12-01", "2026-12-31")).thenReturn(List.of(drink));
        try (XSSFWorkbook wb = workbook("drink-card-consumption")) {
            Row line = wb.getSheet("酒卡消耗记录").getRow(1);
            assertEquals(2500, line.getCell(5).getNumericCellValue());
            assertEquals(2.5, line.getCell(6).getNumericCellValue());
            Sheet info = wb.getSheet("报表说明");
            assertEquals(2500, info.getRow(4).getCell(1).getNumericCellValue());
            assertEquals(2.5, info.getRow(5).getCell(1).getNumericCellValue());
        }

        Map<String, Object> game = row("businessNo", "BATTLE-3", "playerSid", "P001", "playerName", "玩家",
                "productSummary", "游戏卡", "quantity", 3L, "statusText", "已扣减", "operatorName", "系统");
        when(records.all("GAME_CARD", "2026-12-01", "2026-12-31")).thenReturn(List.of(game));
        try (XSSFWorkbook wb = workbook("game-card-consumption")) {
            assertEquals(3, wb.getSheet("游戏卡消耗记录").getRow(1).getCell(5).getNumericCellValue());
            assertEquals(3, wb.getSheet("报表说明").getRow(4).getCell(1).getNumericCellValue());
        }
    }

    @Test
    void giftWorkbookPreservesActualContentAndHistoryNote() throws Exception {
        Map<String, Object> gift = row("businessNo", "VOUCHER-8", "playerSid", "P001", "playerName", "玩家",
                "giftName", "自选礼包", "actualContent", "徽章、啤酒", "quantity", 1L, "statusText", "已兑换",
                "operatorName", "店长", "createdAt", "2026-12-22T12:00:00", "historyNote", "历史说明");
        when(records.all("GIFT", "2026-12-01", "2026-12-31")).thenReturn(List.of(gift));

        try (XSSFWorkbook wb = workbook("gift-redemptions")) {
            Row line = wb.getSheet("兑换记录").getRow(1);
            assertEquals("徽章、啤酒", line.getCell(4).getStringCellValue());
            assertEquals("历史说明", line.getCell(9).getStringCellValue());
            assertTrue(wb.getSheet("报表说明").getRow(4).getCell(1).getStringCellValue().contains("每个礼包凭证"));
        }
        assertTrue(service.keys().containsAll(List.of("payment-records", "drink-card-consumption", "game-card-consumption", "gift-redemptions")));
    }

    @Test
    void rejectsUnknownReportAndReversedDates() {
        assertThrows(BusinessException.class, () -> service.export("unknown", start, end));
        assertThrows(BusinessException.class, () -> service.export("payment-records", end, start));
    }

    private XSSFWorkbook workbook(String key) throws Exception {
        return new XSSFWorkbook(new ByteArrayInputStream(service.export(key, start, end)));
    }

    private static Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) row.put(String.valueOf(values[i]), values[i + 1]);
        return row;
    }
}
