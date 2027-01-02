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
    @GetMapping("/choices/pending")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<List<Map<String,Object>>> pending(@RequestParam String phone) {
        return ApiResult.ok(service.pendingByPhone(phone));
    }
    @PostMapping("/choices/{code}/redeem")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<Map<String, Object>> redeemChoice(@PathVariable String code, @RequestBody ChoiceRedemption req,
                                                       @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.redeemChoice(idemKey, code, req));
    }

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

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        service.deleteGift(id);
        return ApiResult.ok(null);
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize("@perm.has('gift:issue')")
    public ApiResult<Map<String, Object>> issue(@PathVariable Long id, @Valid @RequestBody IssueRequest req,
                                                @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        IssueRequest fixed = new IssueRequest(req.playerSid(), id, req.expireDays(), req.remark(), req.quantity());
        return ApiResult.ok(service.issue(idemKey, fixed));
    }

    @GetMapping("/reward-products")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<List<Map<String, Object>>> rewardProducts() { return ApiResult.ok(service.rewardProducts()); }

    @PostMapping("/reward-products")
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Map<String, Object>> createRewardProduct(@Valid @RequestBody RewardProductRequest req) {
        return ApiResult.ok(service.createRewardProduct(req));
    }

    @PutMapping("/reward-products/{id}")
    @PreAuthorize("@perm.has('gift:create')")
    public ApiResult<Void> updateRewardProduct(@PathVariable Long id, @Valid @RequestBody RewardProductRequest req) {
        service.updateRewardProduct(id, req);
        return ApiResult.ok(null);
    }

    @GetMapping("/holdings")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<Map<String, Object>> holdings(@RequestParam(required = false) String playerSid,
                                                   @RequestParam(required = false) Long giftId,
                                                   @RequestParam(required = false) Integer status,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.holdings(page, pageSize, playerSid, giftId, status));
    }

    @GetMapping("/records")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<Map<String, Object>> records(@RequestParam(required = false) String playerSid,
                                                  @RequestParam(required = false) Long giftId,
                                                  @RequestParam(required = false) String action,
                                                  @RequestParam(required = false) String from,
                                                  @RequestParam(required = false) String to,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.records(page, pageSize, playerSid, giftId, action, from, to));
    }

    @GetMapping("/vouchers")
    @PreAuthorize("@perm.has('gift:view')")
    public ApiResult<List<Map<String, Object>>> vouchers(@RequestParam String playerSid,
                                                          @RequestParam(required = false) Integer status) {
        return ApiResult.ok(service.vouchers(playerSid, status));
    }

    @GetMapping("/vouchers/lookup")
    @PreAuthorize("@perm.has('gift:redeem')")
    public ApiResult<Map<String, Object>> lookup(@RequestParam String code) {
        return ApiResult.ok(service.lookupVoucher(code));
    }

    @PostMapping("/redeem")
    @PreAuthorize("@perm.has('gift:redeem')")
    public ApiResult<Map<String, Object>> redeem(@Valid @RequestBody RedeemRequest req,
                                                  @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.redeem(idemKey, req.code()));
    }
}
