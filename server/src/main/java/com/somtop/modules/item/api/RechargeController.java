package com.somtop.modules.item.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.item.api.dto.CatalogDtos.*;
import com.somtop.modules.item.application.RechargeService;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.player.api.dto.PlayerDtos.RechargeRequest;
import com.somtop.modules.player.api.dto.PlayerDtos.RechargeTierRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class RechargeController {
    private final RechargeService rechargeService;
    public RechargeController(RechargeService rechargeService) { this.rechargeService = rechargeService; }

    @GetMapping("/recharge-tiers")
    @PreAuthorize("@perm.has('recharge:view')")
    public ApiResult<List<?>> tiers() { return ApiResult.ok(rechargeService.list()); }

    @PostMapping("/recharge-tiers")
    @PreAuthorize("@perm.has('recharge:create')")
    public ApiResult<?> createTier(@Valid @RequestBody RechargeTierRequest request) {
        return ApiResult.ok(rechargeService.create(request));
    }

    @PatchMapping("/recharge-tiers/{id}")
    @PreAuthorize("@perm.has('recharge:create')")
    public ApiResult<Void> updateTier(@PathVariable Long id, @Valid @RequestBody RechargeTierRequest request) {
        rechargeService.update(id, request);
        return ApiResult.ok(null);
    }

    @PostMapping("/recharges")
    @PreAuthorize("@perm.has('recharge:create')")
    public ApiResult<AssetSummary> recharge(@Valid @RequestBody RechargeRequest request,
                                            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(rechargeService.recharge(idemKey, request));
    }
}
