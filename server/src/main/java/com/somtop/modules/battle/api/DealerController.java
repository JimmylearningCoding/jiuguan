package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.application.DealerOverviewService;
import com.somtop.modules.battle.domain.WorkLogView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dealer")
public class DealerController {
    private final DealerOverviewService service;
    public DealerController(DealerOverviewService service) { this.service = service; }

    @GetMapping("/overview")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String, Object>> overview() { return ApiResult.ok(service.overview()); }

    @GetMapping("/work-logs")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<WorkLogView>> workLogs() { return ApiResult.ok(service.workLogs()); }
}
