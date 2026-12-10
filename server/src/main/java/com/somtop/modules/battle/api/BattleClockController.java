package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.application.BattleClockService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/battles/{battleId}/clock")
public class BattleClockController {
    public record Command(String action, String reason) {}
    private final BattleClockService clock;

    public BattleClockController(BattleClockService clock) { this.clock = clock; }

    @GetMapping
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<BattleClockService.State> state(@PathVariable Long battleId) {
        return ApiResult.ok(clock.state(battleId));
    }

    @PostMapping("/control")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BattleClockService.State> control(@PathVariable Long battleId, @RequestBody Command command) {
        return ApiResult.ok(clock.control(battleId, command.action(), command.reason()));
    }
}
