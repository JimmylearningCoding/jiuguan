package com.somtop.modules.gift.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.context.TenantContext;
import com.somtop.modules.gift.application.GiftService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customer/gifts")
public class CustomerGiftController {
    private final GiftService service;
    public CustomerGiftController(GiftService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> list() {
        return ApiResult.ok(service.customerVouchers(TenantContext.userId()));
    }
}
