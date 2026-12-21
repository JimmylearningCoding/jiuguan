package com.somtop.modules.finance.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.modules.audit.application.AuditService;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FinanceExportTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 18);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final FinanceService finance = new FinanceService(jdbc, mock(AuditService.class), new ObjectMapper());

    @AfterEach void clearTenant() { TenantContext.clear(); }

    @Test void chineseWorkbookKeepsIdentifiersAsTextAndAmountAndDateAsNumbers() throws Exception {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "test", null));
        LocalDateTime paidAt = DAY.atTime(19, 20, 30);
        when(jdbc.queryForList(anyString(), eq(1L), eq(11L), eq(DAY))).thenReturn(List.of(Map.of(
                "id", 123456789012345678L, "bizId", "000147", "sid", "0013", "name", "测试玩家",
                "method", "POS_QR", "amountCent", 8825L, "status", 3, "paidAt", Timestamp.valueOf(paidAt), "remark", "=保留文本"
        )));

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(finance.paymentsXlsx(DAY)))) {
            var sheet = workbook.getSheet("收款明细");
            assertNotNull(sheet);
            assertEquals("收款单号", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("收款金额（元）", sheet.getRow(0).getCell(5).getStringCellValue());
            var row = sheet.getRow(1);
            assertEquals("123456789012345678", row.getCell(0).getStringCellValue());
            assertEquals("000147", row.getCell(1).getStringCellValue());
            assertEquals("0013", row.getCell(2).getStringCellValue());
            assertEquals("POS 扫码", row.getCell(4).getStringCellValue());
            assertEquals(88.25, row.getCell(5).getNumericCellValue());
            assertEquals("#,##0.00", row.getCell(5).getCellStyle().getDataFormatString());
            assertEquals("已退款", row.getCell(6).getStringCellValue());
            assertEquals(paidAt, row.getCell(7).getLocalDateTimeCellValue());
            assertEquals(CellType.STRING, row.getCell(8).getCellType());
            assertTrue(sheet.getPaneInformation().isFreezePane());
        }
    }

    @Test void emptyDayStillExportsChineseHeaders() throws Exception {
        TenantContext.set(new TenantInfo(1L, 11L, 2L, "test", null));
        when(jdbc.queryForList(anyString(), eq(1L), eq(11L), eq(DAY))).thenReturn(List.of());

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(finance.paymentsXlsx(DAY)))) {
            var sheet = workbook.getSheet("收款明细");
            assertEquals(1, sheet.getPhysicalNumberOfRows());
            assertEquals("备注", sheet.getRow(0).getCell(8).getStringCellValue());
        }
    }
}
