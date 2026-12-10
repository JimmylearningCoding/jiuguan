package com.somtop.modules.rank.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.player.application.CustomerAppService;
import org.springframework.security.access.prepost.PreAuthorize;
import com.somtop.modules.rank.application.RankSystemService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/rank")
public class RankAdminController {
    private final CustomerAppService customerAppService;
    private final JdbcTemplate jdbc;
    private final RankSystemService rankSystemService;
    public RankAdminController(CustomerAppService customerAppService, JdbcTemplate jdbc, RankSystemService rankSystemService) {
        this.customerAppService = customerAppService;
        this.jdbc = jdbc;
        this.rankSystemService = rankSystemService;
    }

    @GetMapping("/system")
    @PreAuthorize("@perm.has('rank:view')")
    public ApiResult<Map<String, Object>> system() { return ApiResult.ok(rankSystemService.system()); }

    @PutMapping("/system")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Map<String, Object>> save(@RequestBody Map<String, Object> body) { return ApiResult.ok(rankSystemService.save(body)); }

    @PostMapping("/system/import-defaults")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Map<String, Object>> importDefaults(@RequestParam(required = false) Long seasonId) { return ApiResult.ok(rankSystemService.importDefaults(seasonId)); }

    @PostMapping("/system/sync-next")
    @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Map<String, Object>> syncNext() { return ApiResult.ok(rankSystemService.syncNext()); }

    @GetMapping("/overview")
    @PreAuthorize("@perm.has('rank:view')")
    public ApiResult<Map<String, Object>> overview() {
        Map<String, Object> rank = new LinkedHashMap<>(customerAppService.rank());
        rank.put("rankings", customerAppService.rankingsForAdmin("rank", "all"));
        rank.put("cardRankings", customerAppService.rankingsForAdmin("card", "all"));
        return ApiResult.ok(rank);
    }

    @GetMapping("/reward-logs")
    @PreAuthorize("@perm.has('rank:view')")
    public ApiResult<java.util.List<java.util.Map<String, Object>>> rewardLogs(@RequestParam(required = false) String playerSid) {
        String sql = "SELECT l.id,p.sid,p.name,l.item_id AS itemId,i.name AS itemName,l.change_qty AS quantity,l.biz_id AS bizId,l.created_at AS createdAt FROM as_item_log l JOIN as_player p ON p.id=l.player_id LEFT JOIN it_item i ON i.id=l.item_id WHERE l.tenant_id=? AND l.store_id=? AND l.biz_type='TIER_REWARD' AND l.deleted_at IS NULL";
        java.util.List<Object> args = new java.util.ArrayList<>(java.util.List.of(com.somtop.common.context.TenantContext.tenantId(), com.somtop.common.context.TenantContext.storeId()));
        if (playerSid != null && !playerSid.isBlank()) { sql += " AND p.sid=?"; args.add(playerSid); }
        return ApiResult.ok(jdbc.queryForList(sql + " ORDER BY l.id DESC LIMIT 100", args.toArray()));
    }
}
