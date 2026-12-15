package com.somtop.modules.player.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.player.api.dto.PlayerDtos.*;
import com.somtop.modules.player.application.PlayerService;
import com.somtop.modules.rank.application.RankSystemService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/players")
public class PlayerController {
    private final PlayerService playerService;
    private final AssetService assetService;
    private final RankSystemService rankSystemService;

    public PlayerController(PlayerService playerService, AssetService assetService, RankSystemService rankSystemService) {
        this.playerService = playerService;
        this.assetService = assetService;
        this.rankSystemService = rankSystemService;
    }

    @GetMapping
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<PageResponse> page(@RequestParam(required = false) String keyword,
                                        @RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(playerService.page(keyword, page, pageSize));
    }

    @PostMapping
    @PreAuthorize("@perm.has('player:create')")
    public ApiResult<PlayerVO> create(@Valid @RequestBody CreatePlayerRequest request) {
        return ApiResult.ok(playerService.create(request.name(), request.phone(), request.avatarUrl()));
    }

    @GetMapping("/overview")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<Map<String, Object>> overview(@RequestParam(required = false) String sid,
                                                    @RequestParam(required = false) String name,
                                                    @RequestParam(required = false) String phone,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(playerService.overview(sid, name, phone, page, pageSize));
    }

    @GetMapping("/{sid}")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<AssetSummary> get(@PathVariable String sid) {
        return ApiResult.ok(assetService.summary(sid));
    }

    @PatchMapping("/{sid}")
    @PreAuthorize("@perm.has('player:update')")
    public ApiResult<Void> update(@PathVariable String sid, @RequestBody UpdatePlayerRequest request) {
        playerService.update(sid, request.name(), request.phone(), request.avatarUrl(), request.status(), request.specialScoreDelta());
        return ApiResult.ok(null);
    }

    @GetMapping("/{sid}/assets")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<AssetSummary> assets(@PathVariable String sid) {
        return ApiResult.ok(assetService.summary(sid));
    }

    @GetMapping("/{sid}/customer-account")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<java.util.Map<String, Object>> customerAccount(@PathVariable String sid) {
        return ApiResult.ok(playerService.customerAccount(sid));
    }

    @PostMapping("/{sid}/customer-password/reset")
    @PreAuthorize("@perm.has('customer:password:reset')")
    public ApiResult<Void> resetCustomerPassword(@PathVariable String sid,
                                                 @Valid @RequestBody ResetCustomerPasswordRequest request) {
        playerService.resetCustomerPassword(sid, request.password());
        return ApiResult.ok(null);
    }

    @GetMapping("/{sid}/transactions")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<Map<String, Object>> transactions(@PathVariable String sid,
                                                        @RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(playerService.transactions(sid, page, pageSize));
    }

    @GetMapping("/{sid}/rank")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<Map<String, Object>> rank(@PathVariable String sid) {
        return ApiResult.ok(rankSystemService.playerRank(sid));
    }

    @GetMapping("/{sid}/assets/logs")
    @PreAuthorize("@perm.has('player:view')")
    public ApiResult<Map<String, Object>> logs(@PathVariable String sid,
                                               @RequestParam(defaultValue = "wallet") String type,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int pageSize) {
        Object rows = "item".equalsIgnoreCase(type)
                ? assetService.itemLogs(sid, page, pageSize)
                : assetService.walletLogs(sid, page, pageSize);
        return ApiResult.ok(Map.of("rows", rows, "type", type, "page", page, "pageSize", pageSize));
    }

    @PostMapping("/{sid}/wallet-adjustments")
    @PreAuthorize("@perm.has('player:asset:adjust')")
    public ApiResult<AssetSummary> adjustWallet(@PathVariable String sid,
                                                @Valid @RequestBody WalletAdjustRequest request,
                                                @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(assetService.adjustWallet(sid, request, idemKey));
    }

    @PostMapping("/{sid}/item-adjustments")
    @PreAuthorize("@perm.has('player:asset:adjust')")
    public ApiResult<AssetSummary> adjustItem(@PathVariable String sid,
                                              @Valid @RequestBody ItemAdjustRequest request,
                                              @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(assetService.adjustItem(sid, request, idemKey));
    }

    @PostMapping("/{sid}/debts")
    @PreAuthorize("@perm.has('player:asset:adjust')")
    public ApiResult<Void> createDebt(@PathVariable String sid, @Valid @RequestBody DebtCreateRequest request) {
        assetService.createDebt(sid, request);
        return ApiResult.ok(null);
    }

    @PostMapping("/{sid}/debts/{debtId}/clear")
    @PreAuthorize("@perm.has('player:asset:adjust')")
    public ApiResult<Void> clearDebt(@PathVariable String sid, @PathVariable Long debtId,
                                     @Valid @RequestBody DebtClearRequest request) {
        assetService.clearDebt(sid, debtId, request);
        return ApiResult.ok(null);
    }

    @PostMapping("/{sid}/debts/{debtId}/void")
    @PreAuthorize("@perm.has('player:asset:adjust')")
    public ApiResult<Void> voidDebt(@PathVariable String sid, @PathVariable Long debtId,
                                    @Valid @RequestBody DebtVoidRequest request) {
        assetService.voidDebt(sid, debtId, request);
        return ApiResult.ok(null);
    }
}
