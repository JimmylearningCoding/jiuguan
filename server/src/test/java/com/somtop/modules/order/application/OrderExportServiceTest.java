package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.modules.order.api.dto.OrderDtos.*;
import com.somtop.modules.payment.domain.PaymentEntity;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class OrderExportServiceTest {
    @Test void exportsOrderListDetailAndHandler() throws Exception {
        OrderService orderService = mock(OrderService.class);
        OrderVO order = new OrderVO(17L, 10L, "P734", "hzmTest", 2, 8800L, null, 0L,
                8800L, 0L, "PACKAGE_POS", null, "备注", "88元新人", 1,
                "2026-12-17T17:46:12", "2026-12-17T17:46:12", 11L, "发牌员jason", "jason fapai");
        when(orderService.page(2, null, 1, 100)).thenReturn(new PageResponse(List.of(order), 1, 1, 100));
        OrderItemVO item = new OrderItemVO(301L, 1207L, 2209L, 1, 8800L, 0,
                "{\"name\":\"88元新人\",\"skuCode\":\"PKG-1\",\"itemType\":\"PACKAGE\",\"quantity\":1,\"priceCent\":8800,\"drinkCardUnits\":0}");
        PaymentEntity payment = new PaymentEntity();
        payment.method = "POS_QR"; payment.amountCent = 8800L;
        when(orderService.detail(17L)).thenReturn(new OrderDetailVO(order, List.of(item), List.of(payment), List.of()));

        OrderExportService service = new OrderExportService(orderService, new ObjectMapper());
        byte[] data = service.export("done", null, null);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(data))) {
            assertEquals("订单列表", wb.getSheetName(0));
            assertEquals("订单明细", wb.getSheetName(1));
            assertEquals("报表说明", wb.getSheetName(2));
            Sheet list = wb.getSheet("订单列表");
            Row row = list.getRow(1);
            assertEquals(17.0, row.getCell(0).getNumericCellValue());
            assertEquals("发牌员jason", row.getCell(5).getStringCellValue());
            assertEquals("jason fapai", row.getCell(6).getStringCellValue());
            assertEquals("POS 机支付", row.getCell(7).getStringCellValue());
            assertEquals("POS 扫码 ¥88.00", row.getCell(11).getStringCellValue());
            Sheet detail = wb.getSheet("订单明细");
            Row line = detail.getRow(1);
            assertEquals("88元新人", line.getCell(3).getStringCellValue());
            assertEquals("套餐", line.getCell(5).getStringCellValue());
            assertEquals(88.0, line.getCell(7).getNumericCellValue());
        }
        verify(orderService).page(2, null, 1, 100);
        verify(orderService).detail(17L);
    }
}
