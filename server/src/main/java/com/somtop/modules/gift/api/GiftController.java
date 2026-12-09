package com.somtop.modules.gift.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.gift.api.dto.GiftDtos.*;
import com.somtop.modules.gift.application.GiftService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/gifts")
public class GiftController {
    private final GiftService service;
    public GiftController(GiftService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<List<Map<String, Object>>> list() { return ApiResult.ok(service.listGifts()); }

    @PostMapping
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Map<String, Object>> create(@Valid @RequestBody GiftRequest req) { return ApiResult.ok(service.createGift(req)); }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Void> update(@PathVariable Long id, @Valid @RequestBody GiftRequest req) {
        service.updateGift(id, req);
        return ApiResult.ok(null);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody GiftStatusRequest req) {
        service.updateStatus(id, req);
        return ApiResult.ok(null);
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize("@perm.has('gift:issue')")
    public ApiResult<Map<String, Object>> issue(@PathVariable Long id, @Valid @RequestBody IssueRequest req,
                                                @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        IssueRequest fixed = new IssueRequest(req.playerSid(), id, req.expireDays(), req.remark());
        return ApiResult.ok(service.issue(idemKey, fixed));
    }

    @GetMapping("/reward-products")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<List<Map<String, Object>>> rewardProducts() { return ApiResult.ok(service.rewardProducts()); }

    @GetMapping("/vouchers")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<List<Map<String, Object>>> vouchers(@RequestParam String playerSid,
                                                          @RequestParam(required = false) Integer status) {
        return ApiResult.ok(service.vouchers(playerSid, status));
    }

    @PostMapping("/redeem")
    @PreAuthorize("@perm.has('gift:redeem')")
    public ApiResult<Map<String, Object>> redeem(@Valid @RequestBody RedeemRequest req,
                                                  @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.redeem(idemKey, req.code()));
    }
}
