package com.somtop.modules.audit.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.audit.application.AuditQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {
    private final AuditQueryService service;
    public AuditController(AuditQueryService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('audit:view')")
    public ApiResult<Map<String, Object>> list(@RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int pageSize) {
        List<?> rows = service.page(page, pageSize);
        return ApiResult.ok(Map.of("rows", rows, "total", service.count(), "page", page, "pageSize", pageSize));
    }
}
