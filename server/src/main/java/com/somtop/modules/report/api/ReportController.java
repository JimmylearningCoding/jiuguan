package com.somtop.modules.report.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.report.application.ReportService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final ReportService service;
    public ReportController(ReportService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('finance:view')")
    public ApiResult<Map<String, Object>> catalog() { return ApiResult.ok(service.catalog()); }

    @GetMapping("/{key}/export")
    @PreAuthorize("@perm.has('finance:view')")
    public void export(@PathVariable String key,
                       @RequestParam(required = false) String start,
                       @RequestParam(required = false) String end,
                       @RequestParam(required = false) List<Long> ticketIds,
                       @RequestParam(required = false) List<Long> productIds,
                       HttpServletResponse response) throws Exception {
        byte[] data = service.export(key, start, end, ticketIds, productIds);
        String name = URLEncoder.encode("报表-" + key + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + name);
        response.getOutputStream().write(data);
    }
}
