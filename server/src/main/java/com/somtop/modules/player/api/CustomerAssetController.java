package com.somtop.modules.player.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.player.application.CustomerAssetService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/assets")
public class CustomerAssetController {
    private final CustomerAssetService service;
    public CustomerAssetController(CustomerAssetService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<AssetSummary> mine() { return ApiResult.ok(service.mine()); }
}
