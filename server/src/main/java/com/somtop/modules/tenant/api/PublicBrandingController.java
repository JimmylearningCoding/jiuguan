package com.somtop.modules.tenant.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.tenant.application.TenantBrandingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public")
public class PublicBrandingController {
    private final TenantBrandingService branding;
    public PublicBrandingController(TenantBrandingService branding) { this.branding = branding; }

    @GetMapping("/branding")
    public ApiResult<Map<String, Object>> branding(@RequestParam(required = false) String tenantCode) {
        return ApiResult.ok(branding.branding(tenantCode));
    }
}
