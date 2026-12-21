package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.api.dto.BattleDtos.*;
import com.somtop.modules.battle.application.BattleService;
import com.somtop.modules.battle.application.BattleTableAssignmentService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/v1/battles")
public class BattleController {
    private final BattleService service;
    private final BattleTableAssignmentService assignments;
    public BattleController(BattleService service, BattleTableAssignmentService assignments) {
        this.service = service;
        this.assignments = assignments;
    }

    @GetMapping
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String, Object>> list(@RequestParam(required = false) Integer status,
                                               @RequestParam(required = false) Long battleId,
                                               @RequestParam(required = false) Long templateId,
                                               @RequestParam(required = false) Long roomId,
                                               @RequestParam(required = false) String playerSid,
                                               @RequestParam(required = false) String createdFrom,
                                               @RequestParam(required = false) String createdTo,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(service.page(status, battleId, templateId, roomId, playerSid, createdFrom, createdTo, page, pageSize));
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

    @GetMapping("/{id}/move-plans")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<Map<String, Object>>> movePlans(@PathVariable Long id) {
        return ApiResult.ok(service.movePlans(id));
    }

    @PostMapping("/{id}/move-plans")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<List<Map<String, Object>>> createMovePlan(@PathVariable Long id,
            @Valid @RequestBody MttMovePlanRequest request) {
        return ApiResult.ok(service.createMovePlan(id, request));
    }

    @PostMapping("/{id}/move-plans/{planId}/cancel")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<List<Map<String, Object>>> cancelMovePlan(@PathVariable Long id, @PathVariable Long planId,
            @RequestBody Map<String, String> request) {
        return ApiResult.ok(service.cancelMovePlan(id, planId, request.get("reason")));
    }

    @PostMapping("/{id}/tables/{tableId}/close-move")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> closeMoveSource(@PathVariable Long id, @PathVariable Long tableId) {
        return ApiResult.ok(service.closeMoveSource(id, tableId));
    }

    @GetMapping("/{id}/settlement/mtt-preview")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<SingleTableSettlementPreview> mttSettlementPreview(@PathVariable Long id) {
        return ApiResult.ok(service.previewMttSettlement(id));
    }

    @PostMapping("/{id}/settlement/mtt-auto")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<BattleDetailVO> settleMttAuto(@PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.settleMttAuto(id, idemKey));
    }

    @GetMapping("/{id}/table-assignments")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<TableAssignmentBoardVO> assignments(@PathVariable Long id) {
        return ApiResult.ok(assignments.board(id));
    }

    @PostMapping("/{id}/tables/{tableId}/claim")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TableAssignmentBoardVO> claimTable(@PathVariable Long id, @PathVariable Long tableId) {
        try { return ApiResult.ok(assignments.claim(id, tableId)); }
        catch (RuntimeException e) {
            assignments.recordAssignmentFailure(id, tableId, "BATTLE_TABLE_CLAIM", e.getMessage());
            throw e;
        }
    }

    @PostMapping("/{id}/tables/{tableId}/transfer")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TableAssignmentBoardVO> transferTable(@PathVariable Long id, @PathVariable Long tableId,
                                                           @Valid @RequestBody TransferAssignmentRequest request) {
        try { return ApiResult.ok(assignments.transfer(id, tableId, request.dealerId(), request.reason())); }
        catch (RuntimeException e) {
            assignments.recordAssignmentFailure(id, tableId, "BATTLE_TABLE_TRANSFER", e.getMessage());
            throw e;
        }
    }

    @PostMapping("/{id}/tables/{tableId}/revoke")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TableAssignmentBoardVO> revokeTable(@PathVariable Long id, @PathVariable Long tableId,
                                                         @RequestBody(required = false) RevokeAssignmentRequest request) {
        try { return ApiResult.ok(assignments.revoke(id, tableId, request == null ? null : request.reason())); }
        catch (RuntimeException e) {
            assignments.recordAssignmentFailure(id, tableId, "BATTLE_TABLE_REVOKE", e.getMessage());
            throw e;
        }
    }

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

    @PostMapping("/{id}/players/{sid}/chips-zero")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> zeroChips(@PathVariable Long id, @PathVariable String sid,
                                               @Valid @RequestBody LiveEventRequest request,
                                               @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return playerOperation(id, sid, request.tableId(), "BATTLE_CHIPS_ZERO",
                () -> ApiResult.ok(service.zeroChips(id, sid, request.tableId(), idemKey)));
    }

    @PostMapping("/{id}/players/{sid}/rebuy")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> rebuy(@PathVariable Long id, @PathVariable String sid,
                                           @Valid @RequestBody RebuyRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return playerOperation(id, sid, request.tableId(), "BATTLE_REBUY",
                () -> ApiResult.ok(service.rebuy(id, sid, request.tableId(), request.expectedChips(), idemKey)));
    }

    @PostMapping("/{id}/players/{sid}/add-on")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> addOn(@PathVariable Long id, @PathVariable String sid,
                                           @Valid @RequestBody LiveEventRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return playerOperation(id, sid, request.tableId(), "BATTLE_ADD_ON",
                () -> ApiResult.ok(service.addOn(id, sid, request.tableId(), idemKey)));
    }

    @PostMapping("/{id}/players/{sid}/drop")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> drop(@PathVariable Long id, @PathVariable String sid,
                                          @RequestBody(required = false) DropRequest request,
                                          @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        Long tableId = request == null ? null : request.tableId();
        return playerOperation(id, sid, tableId, "BATTLE_DROP", () -> ApiResult.ok(service.drop(id, sid, tableId,
                request == null ? null : request.reason(), idemKey)));
    }

    @PostMapping("/{id}/players/{sid}/cancel-pending-seat")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> cancelPendingSeat(@PathVariable Long id, @PathVariable String sid,
            @RequestBody LiveEventRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return playerOperation(id, sid, request.tableId(), "BATTLE_SEAT_CANCEL",
                () -> ApiResult.ok(service.cancelPendingSeat(id, sid, request.tableId(), idemKey)));
    }

    @PostMapping("/{id}/players/{sid}/withdraw")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleDetailVO> withdraw(@PathVariable Long id, @PathVariable String sid,
                                              @RequestBody(required = false) WithdrawRequest request,
                                              @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        Long tableId = request == null ? null : request.tableId();
        return playerOperation(id, sid, tableId, "BATTLE_WITHDRAW", () -> ApiResult.ok(service.withdraw(id, sid, tableId,
                request == null ? null : request.reason(), idemKey)));
    }

    @PostMapping("/{id}/settlement")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<BattleDetailVO> settle(@PathVariable Long id, @Valid @RequestBody SettlementRequest request,
                                            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.settle(id, request, idemKey));
    }

    @GetMapping("/{id}/settlement/preview")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<SingleTableSettlementPreview> settlementPreview(@PathVariable Long id) {
        return ApiResult.ok(service.previewSingleTableSettlement(id));
    }

    @PostMapping("/{id}/settlement/auto")
    @PreAuthorize("@perm.has('battle:settle')")
    public ApiResult<BattleDetailVO> settleSingleTable(@PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.settleSingleTable(id, idemKey));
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

    private <T> T playerOperation(Long battleId, String sid, Long tableId, String actionType, Supplier<T> operation) {
        try { return operation.get(); }
        catch (RuntimeException e) {
            assignments.recordPlayerFailure(battleId, sid, tableId, actionType, e.getMessage());
            throw e;
        }
    }
}
