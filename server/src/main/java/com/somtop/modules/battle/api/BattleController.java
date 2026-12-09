package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.api.dto.BattleDtos.*;
import com.somtop.modules.battle.application.BattleService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/battles")
public class BattleController {
    private final BattleService service;
    public BattleController(BattleService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String, Object>> list(@RequestParam(required = false) Integer status,
                                               @RequestParam(required = false) Long battleId,
                                               @RequestParam(required = false) Long templateId,
                                               @RequestParam(required = false) String playerSid,
                                               @RequestParam(required = false) String createdFrom,
                                               @RequestParam(required = false) String createdTo,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.page(status, battleId, templateId, playerSid, createdFrom, createdTo, page, pageSize));
    }

    @PostMapping
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> create(@Valid @RequestBody CreateBattleRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.create(request, idemKey));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<BattleDetailVO> detail(@PathVariable Long id) { return ApiResult.ok(service.detail(id)); }

    @PostMapping("/{id}/open-seating")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> open(@PathVariable Long id) { return ApiResult.ok(service.open(id)); }

    @PostMapping("/{id}/start")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> start(@PathVariable Long id) { return ApiResult.ok(service.start(id)); }

    @PostMapping("/{id}/players")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> join(@PathVariable Long id, @Valid @RequestBody JoinRequest request) {
        return ApiResult.ok(service.join(id, request));
    }

    @PostMapping("/{id}/players/{sid}/seat")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> seat(@PathVariable Long id, @PathVariable String sid,
                                          @Valid @RequestBody SeatRequest request) {
        return ApiResult.ok(service.seat(id, sid, request));
    }

    @PostMapping("/{id}/players/{sid}/rebuy")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> rebuy(@PathVariable Long id, @PathVariable String sid,
                                           @RequestBody(required = false) RebuyRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        RebuyRequest req = new RebuyRequest(sid, request == null ? null : request.payMethod());
        return ApiResult.ok(service.rebuy(id, req, idemKey));
    }

    @PostMapping("/{id}/players/{sid}/drop")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> drop(@PathVariable Long id, @PathVariable String sid) {
        return ApiResult.ok(service.drop(id, sid));
    }

    @PostMapping("/{id}/players/{sid}/withdraw")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> withdraw(@PathVariable Long id, @PathVariable String sid) {
        return ApiResult.ok(service.withdraw(id, sid));
    }

    @PostMapping("/{id}/settlement")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<BattleDetailVO> settle(@PathVariable Long id, @Valid @RequestBody SettlementRequest request,
                                            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.settle(id, request, idemKey));
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("@perm.has('battle:void')")
    public ApiResult<BattleDetailVO> voidBattle(@PathVariable Long id, @Valid @RequestBody VoidRequest request,
                                                @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.voidBattle(id, request, idemKey));
    }

    @GetMapping("/{id}/work-logs")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<WorkLogVO>> workLogs(@PathVariable Long id) { return ApiResult.ok(service.workLogs(id)); }

    @PutMapping("/{id}/work-logs/{logId}")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<WorkLogVO> updateWorkLog(@PathVariable Long id, @PathVariable Long logId,
                                              @RequestBody WorkLogUpdateRequest request) {
        return ApiResult.ok(service.updateWorkLog(id, logId, request));
    }
}
