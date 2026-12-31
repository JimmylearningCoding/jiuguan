package com.somtop.modules.player.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.asset.domain.DebtEntity;
import com.somtop.modules.player.application.CustomerAppService;
import com.somtop.modules.player.application.CustomerAssetService;
import com.somtop.modules.order.application.OrderService;
import com.somtop.modules.battle.application.BattleService;
import com.somtop.modules.battle.api.dto.BattleDtos.SeatRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerAppController {
    private final CustomerAppService service;
    private final CustomerAssetService assetService;
    private final OrderService orderService;
    private final BattleService battleService;

    public CustomerAppController(CustomerAppService service, CustomerAssetService assetService, OrderService orderService, BattleService battleService) {
        this.service = service;
        this.assetService = assetService;
        this.orderService = orderService;
        this.battleService = battleService;
    }

    public record ProfileRequest(String nickname, String avatarUrl) {}

    @GetMapping("/public/battle-rooms")
    public ApiResult<Map<String, Object>> publicBattleRooms(@RequestParam(required = false) Long storeId) {
        return ApiResult.ok(service.publicBattleRooms(storeId));
    }

    @GetMapping("/public/home")
    public ApiResult<Map<String, Object>> publicHome(@RequestParam(required = false) Long storeId) {
        return ApiResult.ok(service.publicHome(storeId));
    }

    @GetMapping("/public/booth")
    public ApiResult<Map<String, Object>> publicBooth(@RequestParam Long storeId, @RequestParam Long boothId) {
        return ApiResult.ok(service.publicBooth(storeId, boothId));
    }

    @GetMapping("/public/delivery-locations")
    public ApiResult<Map<String, Object>> publicDeliveryLocations(@RequestParam(required = false) Long storeId) {
        return ApiResult.ok(service.publicDeliveryLocations(storeId));
    }

    @GetMapping("/packages")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> packages() { return ApiResult.ok(orderService.availablePackages()); }

    @GetMapping("/home")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> home() { return ApiResult.ok(service.home()); }

    @GetMapping("/battles")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> battles() { return ApiResult.ok(service.battles()); }

    @GetMapping("/current-seat")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> currentSeat() { return ApiResult.ok(service.currentSeat()); }

    @GetMapping("/battles/{id}")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> battle(@PathVariable Long id) { return ApiResult.ok(service.battle(id)); }

    @PostMapping("/battles/{id}/join")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> join(@PathVariable Long id) {
        battleService.joinCustomer(id);
        return ApiResult.ok(service.battle(id));
    }

    public record CustomerSeatRequest(Long roomId, Long tableId, Integer seatNo) {}

    @PostMapping("/battles/{id}/reserve-seat")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> reserveSeat(@PathVariable Long id, @RequestBody CustomerSeatRequest request) {
        if (request.roomId() == null || request.tableId() == null || request.seatNo() == null)
            throw new com.somtop.common.exception.BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "请扫描有效的桌位码");
        battleService.reserveCustomerSeat(id, new SeatRequest(request.tableId(), request.seatNo()), request.roomId());
        return ApiResult.ok(service.battle(id));
    }

    @PostMapping("/battles/{id}/seat")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> confirmSeat(@PathVariable Long id, @RequestBody CustomerSeatRequest request) {
        if (request.roomId() == null || request.tableId() == null || request.seatNo() == null)
            throw new com.somtop.common.exception.BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "请扫描有效的桌位码");
        battleService.seatCustomer(id, new SeatRequest(request.tableId(), request.seatNo()), request.roomId());
        return ApiResult.ok(service.battle(id));
    }

    @GetMapping("/seat")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> seat(@RequestParam Long roomId, @RequestParam Integer seatNo) {
        Map<String, Object> row = service.seat(roomId, seatNo);
        if (Boolean.TRUE.equals(row.get("found")) && !Boolean.TRUE.equals(row.get("moveAllowed"))
                && !Boolean.TRUE.equals(row.get("occupied")) && ((Number) row.get("status")).intValue() == 2) {
            row.put("lateOffer", battleService.lateOffer(((Number) row.get("battleId")).longValue(),
                    ((Number) row.get("tableId")).longValue(), seatNo));
        }
        return ApiResult.ok(row);
    }

    public record LateSeatRequest(Long roomId, Long tableId, Integer seatNo, BattleService.LateOffer offer) {}

    @PostMapping("/battles/{id}/late-join")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> lateJoin(@PathVariable Long id, @RequestBody LateSeatRequest request) {
        battleService.lateJoin(id, request.roomId(), request.tableId(), request.seatNo(), request.offer());
        return ApiResult.ok(service.battle(id));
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

    @GetMapping("/journey")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<Map<String, Object>>> journey() { return ApiResult.ok(service.journey()); }

    @GetMapping("/debts")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<List<DebtEntity>> debts() { return ApiResult.ok(assetService.mine().debts()); }
}
