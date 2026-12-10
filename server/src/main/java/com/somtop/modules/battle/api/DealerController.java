package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.application.DealerOverviewService;
import com.somtop.modules.battle.domain.WorkLogView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    @PreAuthorize("@perm.has('dealer:operation')")
    public ApiResult<Map<String, Object>> overview(@RequestParam(defaultValue = "today") String period) { return ApiResult.ok(service.overview(period)); }

    @GetMapping("/work-logs")
    @PreAuthorize("@perm.has('dealer:worklog')")
    public ApiResult<List<WorkLogView>> workLogs(@RequestParam(defaultValue = "week") String period) { return ApiResult.ok(service.workLogs(period)); }

    @GetMapping("/consumption-ranking")
    @PreAuthorize("@perm.has('dealer:operation')")
    public ApiResult<Map<String, Object>> consumptionRanking(@RequestParam(defaultValue = "week") String period,
                                                              @RequestParam(defaultValue = "1") int page) {
        return ApiResult.ok(service.consumptionRanking(period, page));
    }
}
