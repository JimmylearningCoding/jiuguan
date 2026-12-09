package com.somtop.modules.tenant.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.tenant.application.StoreService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/stores")
public class StoreController {
    private final StoreService storeService;
    public StoreController(StoreService storeService) { this.storeService = storeService; }

    @GetMapping
    @PreAuthorize("@perm.has('store:view')")
    public ApiResult<List<StoreVO>> list() { return ApiResult.ok(storeService.listForCurrentUser()); }

    @PostMapping
    @PreAuthorize("@perm.has('store:create')")
    public ApiResult<StoreVO> create(@Valid @RequestBody CreateStoreRequest request) {
        return ApiResult.ok(storeService.create(request.name(), request.address(), request.logoUrl(), request.bannerUrl()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody UpdateStoreRequest request) {
        storeService.update(id, request.name(), request.address(), request.logoUrl(), request.bannerUrl());
        return ApiResult.ok(null);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("@perm.has('store:status')")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        storeService.updateStatus(id, body.getOrDefault("status", 1));
        return ApiResult.ok(null);
    }
}
