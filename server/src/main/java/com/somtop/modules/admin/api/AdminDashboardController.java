package com.somtop.modules.admin.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.admin.application.AdminDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import com.somtop.modules.battle.domain.WorkLogView;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminDashboardController {
    private final AdminDashboardService service;
    public AdminDashboardController(AdminDashboardService service) { this.service = service; }

    @GetMapping("/dashboard")
    @PreAuthorize("@perm.has('dashboard:view')")
    public ApiResult<Map<String, Object>> dashboard() { return ApiResult.ok(service.dashboard()); }

    @GetMapping("/work-logs")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<WorkLogView>> workLogs() {
        return ApiResult.ok(service.workLogs());
    }

    @PutMapping("/store-logo")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Void> updateLogo(@RequestBody Map<String, String> body) {
        service.updateLogo(body.get("logoUrl"));
        return ApiResult.ok(null);
    }

    @PutMapping("/store-settings")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Map<String, Object>> updateSettings(@RequestBody Map<String, Object> settings) {
        return ApiResult.ok(service.updateSettings(settings));
    }
}
