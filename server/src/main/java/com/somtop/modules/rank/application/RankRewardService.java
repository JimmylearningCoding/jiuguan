package com.somtop.modules.rank.application;

import com.somtop.common.context.TenantContext;
import com.somtop.modules.asset.application.AssetService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Service
public class RankRewardService {
    private final JdbcTemplate jdbc;
    private final AssetService assetService;

    public RankRewardService(JdbcTemplate jdbc, AssetService assetService) {
        this.jdbc = jdbc;
        this.assetService = assetService;
    }

    /** 结算后按当前段位自动补发一次段位权益；item_log 幂等键保证不重复。 */
    public void grantForSids(Collection<String> sids) {
        List<Map<String, Object>> seasons = jdbc.queryForList("SELECT id FROM rk_season WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL ORDER BY id DESC LIMIT 1", TenantContext.tenantId(), TenantContext.storeId());
        if (seasons.isEmpty()) return;
        long seasonId = ((Number) seasons.get(0).get("id")).longValue();
        for (String sid : sids) {
            List<Map<String, Object>> players = jdbc.queryForList("SELECT id FROM as_player WHERE tenant_id=? AND store_id=? AND sid=? AND deleted_at IS NULL", TenantContext.tenantId(), TenantContext.storeId(), sid);
            if (players.isEmpty()) continue;
            long playerId = ((Number) players.get(0).get("id")).longValue();
            List<Map<String, Object>> points = jdbc.queryForList("SELECT score FROM as_points_account WHERE tenant_id=? AND store_id=? AND player_id=? AND season_id=?", TenantContext.tenantId(), TenantContext.storeId(), playerId, seasonId);
            int score = points.isEmpty() ? 0 : ((Number) points.get(0).get("score")).intValue();
            List<Map<String, Object>> tiers = jdbc.queryForList("SELECT id FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=? AND min_score<=? ORDER BY min_score DESC LIMIT 1", TenantContext.tenantId(), TenantContext.storeId(), seasonId, score);
            if (tiers.isEmpty()) continue;
            long tierId = ((Number) tiers.get(0).get("id")).longValue();
            List<Map<String, Object>> rewards = jdbc.queryForList("SELECT id,reward_type AS rewardType,item_id AS itemId,quantity,expire_days AS expireDays FROM rk_tier_reward WHERE tenant_id=? AND store_id=? AND tier_id=?", TenantContext.tenantId(), TenantContext.storeId(), tierId);
            for (Map<String, Object> r : rewards) {
                Object itemId = r.get("itemId");
                if (itemId == null) continue;
                int qty = ((Number) r.get("quantity")).intValue();
                Integer days = r.get("expireDays") == null ? null : ((Number) r.get("expireDays")).intValue();
                assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), playerId,
                        ((Number) itemId).longValue(), qty, "TIER_REWARD", "SEASON-" + seasonId,
                        "tier:" + seasonId + ":" + tierId + ":" + r.get("id") + ":" + playerId, "段位权益", days);
            }
        }
    }
}
