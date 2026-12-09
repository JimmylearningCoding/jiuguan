package com.somtop.modules.worklog.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.worklog.application.DealerWorkLogService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class DealerWorkLogController {
    private final DealerWorkLogService service;
    public DealerWorkLogController(DealerWorkLogService service) { this.service = service; }

    @GetMapping("/dealer-work-logs")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String,Object>> list(@RequestParam(defaultValue = "1") Integer page,
                                              @RequestParam(defaultValue = "20") Integer pageSize,
                                              @RequestParam(required = false) Long battleId,
                                              @RequestParam(required = false) String battleType,
                                              @RequestParam(required = false) Integer status,
                                              @RequestParam(required = false) Long gmId,
                                              @RequestParam(required = false) String start,
                                              @RequestParam(required = false) String end) {
        return ApiResult.ok(service.list(page, pageSize, battleId, battleType, status, gmId, start, end));
    }

    @GetMapping("/battles/{battleId}/dealer-work-hours")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String,Object>> detail(@PathVariable Long battleId) { return ApiResult.ok(service.detail(battleId)); }

    @PutMapping("/battles/{battleId}/dealer-work-hours")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<Void> save(@PathVariable Long battleId, @RequestBody Map<String,Object> body) { service.save(battleId, body); return ApiResult.ok(null); }
}
