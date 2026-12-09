package com.somtop.modules.rank.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.player.application.CustomerAppService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/rank")
public class RankAdminController {
    private final CustomerAppService customerAppService;
    private final JdbcTemplate jdbc;
    public RankAdminController(CustomerAppService customerAppService, JdbcTemplate jdbc) {
        this.customerAppService = customerAppService;
        this.jdbc = jdbc;
    }

    @GetMapping("/overview")
    @PreAuthorize("@perm.has('rank:view')")
    public ApiResult<Map<String, Object>> overview() {
        Map<String, Object> rank = new LinkedHashMap<>(customerAppService.rank());
        rank.put("rankings", customerAppService.rankings("rank", "all"));
        rank.put("cardRankings", customerAppService.rankings("card", "all"));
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
