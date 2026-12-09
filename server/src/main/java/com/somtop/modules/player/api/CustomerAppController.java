package com.somtop.modules.player.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.asset.domain.DebtEntity;
import com.somtop.modules.player.application.CustomerAppService;
import com.somtop.modules.player.application.CustomerAssetService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerAppController {
    private final CustomerAppService service;
    private final CustomerAssetService assetService;

    public CustomerAppController(CustomerAppService service, CustomerAssetService assetService) {
        this.service = service;
        this.assetService = assetService;
    }

    public record ProfileRequest(String nickname, String avatarUrl) {}

    @GetMapping("/home")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> home() { return ApiResult.ok(service.home()); }

    @GetMapping("/stores")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> stores() { return ApiResult.ok(service.stores()); }

    @GetMapping("/battles")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> battles() { return ApiResult.ok(service.battles()); }

    @GetMapping("/battles/{id}")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> battle(@PathVariable Long id) { return ApiResult.ok(service.battle(id)); }

    @GetMapping("/seat")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> seat(@RequestParam Long roomId, @RequestParam Integer seatNo) {
        return ApiResult.ok(service.seat(roomId, seatNo));
    }

    @GetMapping("/rank")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> rank() { return ApiResult.ok(service.rank()); }

    @GetMapping("/rankings")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> rankings(@RequestParam(defaultValue = "rank") String type,
                                                         @RequestParam(defaultValue = "all") String period) {
        return ApiResult.ok(service.rankings(type, period));
    }

    @GetMapping("/profile")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> profile() { return ApiResult.ok(service.profile()); }

    @PatchMapping("/profile")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Void> updateProfile(@RequestBody ProfileRequest request) {
        service.updateProfile(request.nickname(), request.avatarUrl());
        return ApiResult.ok(null);
    }

    @GetMapping("/assets/logs")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> logs(@RequestParam(defaultValue = "wallet") String type,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.logs(type, page, pageSize));
    }

    @GetMapping("/debts")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<DebtEntity>> debts() { return ApiResult.ok(assetService.mine().debts()); }
}
