package com.somtop.modules.finance.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.finance.application.BusinessDataService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/business-data")
public class BusinessDataController {
    private final BusinessDataService service;
    public BusinessDataController(BusinessDataService service) { this.service = service; }

    @GetMapping("/summary")
    @PreAuthorize("@perm.has('finance:view')")
    public ApiResult<Map<String, Object>> summary(@RequestParam(required = false) String start,
                                                   @RequestParam(required = false) String end,
                                                   @RequestParam(required = false) String groupBy,
                                                   @RequestParam(required = false) String playerSid,
                                                   @RequestParam(required = false) String nickname) {
        return ApiResult.ok(service.summary(start, end, groupBy, playerSid, nickname));
    }
}
