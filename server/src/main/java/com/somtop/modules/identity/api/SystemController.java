package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.context.TenantContext;
import com.somtop.common.security.JwtUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {
    @GetMapping("/ping")
    @PreAuthorize("@perm.has('system:ping')")
    public ApiResult<Map<String, Object>> ping(@AuthenticationPrincipal JwtUser user) {
        return ApiResult.ok(Map.of("ok", true, "tenantId", TenantContext.tenantId(),
                "storeId", TenantContext.storeId(), "userId", user.userId(),
                "audience", user.audience(), "actorId", user.actorId() == null ? 0 : user.actorId()));
    }
}
