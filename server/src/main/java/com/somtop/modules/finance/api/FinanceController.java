package com.somtop.modules.finance.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.finance.application.FinanceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {
    private final FinanceService service;
    public FinanceController(FinanceService service) { this.service = service; }

    public record CloseRequest(String date, String remark) {}

    @GetMapping("/reconciliation")
    @PreAuthorize("@perm.has('finance:view')")
    public ApiResult<Map<String, Object>> reconciliation(@RequestParam(required = false) String date) {
        return ApiResult.ok(service.reconciliation(date));
    }

    @GetMapping("/export")
    @PreAuthorize("@perm.has('finance:view')")
    public void export(@RequestParam(required = false) String date, HttpServletResponse response) throws IOException {
        String d = date == null || date.isBlank() ? java.time.LocalDate.now().toString() : date;
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"finance-" + d + ".csv\"");
        response.getOutputStream().write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        response.getOutputStream().write(service.paymentsCsv(d).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @GetMapping("/export.xlsx")
    @PreAuthorize("@perm.has('finance:view')")
    public void exportExcel(@RequestParam(required = false) String date, HttpServletResponse response) throws IOException {
        LocalDate day;
        try {
            day = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择有效的对账日期");
        }
        byte[] data = service.paymentsXlsx(day);
        String filename = URLEncoder.encode("财务对账-" + day + ".xlsx", StandardCharsets.UTF_8);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + filename);
        response.getOutputStream().write(data);
    }

    @GetMapping("/closes")
    @PreAuthorize("@perm.has('finance:view')")
    public ApiResult<Map<String, Object>> closes(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.closes(page, pageSize));
    }

    @PostMapping("/closes")
    @PreAuthorize("@perm.has('finance:reconcile')")
    public ApiResult<Map<String, Object>> close(@RequestBody CloseRequest request) {
        return ApiResult.ok(service.close(request.date(), request.remark()));
    }
}
