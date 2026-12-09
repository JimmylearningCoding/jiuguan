package com.somtop.modules.player.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.asset.domain.*;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.identity.domain.CustomerEntity;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

@Service
public class CustomerAppService {
    private final JdbcTemplate jdbc;
    private final PlayerMapper playerMapper;
    private final CustomerMapper customerMapper;
    private final AssetService assetService;
    private final ObjectMapper objectMapper;

    public CustomerAppService(JdbcTemplate jdbc, PlayerMapper playerMapper, CustomerMapper customerMapper,
                              AssetService assetService, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.playerMapper = playerMapper;
        this.customerMapper = customerMapper;
        this.assetService = assetService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> home() {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), customerId = TenantContext.userId();
        Map<String, Object> store = map(jdbc.queryForMap("SELECT id,name,address,logo_url AS logoUrl,banner_url AS bannerUrl FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", storeId, tenantId));
        PlayerEntity player = playerMapper.findByCustomer(tenantId, storeId, customerId);
        Map<String, Object> assets = player == null ? Map.of() : assetBrief(player);
        List<Map<String, Object>> notices = jdbc.queryForList("SELECT id,title,type,body1 AS body,image_url AS imageUrl FROM mk_notice WHERE tenant_id=? AND store_id=? AND enabled=1 AND deleted_at IS NULL AND (expire_at IS NULL OR expire_at>NOW(3)) ORDER BY sort,id", tenantId, storeId);
        List<Map<String, Object>> battles = battles();
        List<Map<String, Object>> top = rankings("rank", "all");
        return Map.of("store", store, "assets", assets, "notices", notices, "battles", battles.subList(0, Math.min(3, battles.size())), "topRanking", top.subList(0, Math.min(3, top.size())));
    }

    public List<Map<String, Object>> stores() {
        return jdbc.queryForList("SELECT id,name,address,logo_url AS logoUrl,status FROM tn_store WHERE tenant_id=? AND deleted_at IS NULL AND status<>0 ORDER BY id", TenantContext.tenantId());
    }

    public List<Map<String, Object>> battles() {
        return jdbc.queryForList("SELECT b.id,b.name,b.status,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime," +
                "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL) AS playerCount," +
                "(SELECT COUNT(1) FROM bt_battle_table t WHERE t.battle_id=b.id AND t.deleted_at IS NULL) AS tableCount " +
                "FROM bt_battle b WHERE b.tenant_id=? AND b.store_id=? AND b.status IN (0,1,2) AND b.deleted_at IS NULL ORDER BY b.id DESC", TenantContext.tenantId(), TenantContext.storeId());
    }

    public Map<String, Object> battle(Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT b.id,b.name,b.status,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime,b.snapshot_json AS snapshotJson FROM bt_battle b WHERE b.id=? AND b.tenant_id=? AND b.store_id=? AND b.deleted_at IS NULL", id, TenantContext.tenantId(), TenantContext.storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        Map<String, Object> battle = map(rows.get(0));
        Object snapshot = battle.remove("snapshotJson");
        if (snapshot != null) {
            try {
                JsonNode card = objectMapper.readTree(snapshot.toString()).path("config").path("gameCard");
                if (card.isObject()) {
                    long itemId = card.path("itemId").asLong(0);
                    battle.put("gameCard", Map.of("itemId", itemId, "entryQty", card.path("entryQty").asInt(),
                            "rebuyQty", card.path("rebuyQty").asInt(), "addOnQty", card.path("addOnQty").asInt()));
                    JsonNode config = objectMapper.readTree(snapshot.toString()).path("config");
                    JsonNode chips = config.path("chipConfig");
                    battle.put("chipConfig", Map.of("initial", chips.path("initial").asLong(),
                            "rebuyChips", chips.path("rebuyChips").asLong(), "addOnChips", chips.path("addOnChips").asLong()));
                    JsonNode rules = config.path("liveEventRules");
                    battle.put("liveEventRules", Map.of("rebuyLimit", rules.path("rebuyLimit").asInt(),
                            "addOnLimit", rules.path("addOnLimit").asInt(),
                            "rebuyCutoffMinutes", rules.path("rebuyCutoffMinutes").asInt(),
                            "addOnCutoffMinutes", rules.path("addOnCutoffMinutes").asInt()));
                    Long balance = jdbc.queryForObject("SELECT COALESCE(SUM(b.remaining),0) FROM as_item_batch b JOIN as_player p ON p.id=b.player_id AND p.tenant_id=b.tenant_id AND p.store_id=b.store_id WHERE p.customer_id=? AND p.deleted_at IS NULL AND b.tenant_id=? AND b.store_id=? AND b.item_id=? AND b.remaining>0 AND b.deleted_at IS NULL AND (b.expire_at IS NULL OR b.expire_at>NOW(3))", Long.class, TenantContext.userId(), TenantContext.tenantId(), TenantContext.storeId(), itemId);
                    battle.put("entryCardBalance", balance == null ? 0 : balance);
                }
            } catch (Exception ignored) { /* Older battles may have no usable snapshot. */ }
        }
        List<Map<String, Object>> tables = jdbc.queryForList("SELECT id,room_id AS roomId,table_name AS tableName,seat_count AS seatCount FROM bt_battle_table WHERE battle_id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY id", id, TenantContext.tenantId(), TenantContext.storeId());
        List<Map<String, Object>> players = jdbc.queryForList("SELECT p.name,bp.table_id AS tableId,bp.seat_no AS seatNo,bp.status,(p.customer_id=?) AS isMe," +
                "CASE WHEN p.customer_id=? THEN bp.chips END AS chips,CASE WHEN p.customer_id=? THEN bp.rebuy_count END AS rebuyCount," +
                "CASE WHEN p.customer_id=? THEN bp.add_on_count END AS addOnCount,CASE WHEN p.customer_id=? THEN bp.rank_no END AS rankNo " +
                "FROM bt_battle_player bp JOIN as_player p ON p.id=bp.player_id " +
                "WHERE bp.battle_id=? AND bp.tenant_id=? AND bp.store_id=? AND bp.deleted_at IS NULL ORDER BY bp.id",
                TenantContext.userId(), TenantContext.userId(), TenantContext.userId(), TenantContext.userId(), TenantContext.userId(),
                id, TenantContext.tenantId(), TenantContext.storeId());
        PlayerEntity me = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        List<Map<String, Object>> myItemLogs = me == null ? List.of() : jdbc.queryForList(
                "SELECT l.id,l.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,i.unit,l.batch_id AS batchId," +
                        "l.change_qty AS changeQty,l.biz_type AS bizType,l.remark,l.created_at AS createdAt " +
                        "FROM as_item_log l LEFT JOIN it_item i ON i.id=l.item_id AND i.tenant_id=l.tenant_id AND i.store_id=l.store_id " +
                        "WHERE l.tenant_id=? AND l.store_id=? AND l.player_id=? AND l.biz_id=? " +
                        "AND l.biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON','BATTLE_REWARD') AND l.deleted_at IS NULL ORDER BY l.id DESC LIMIT 20",
                TenantContext.tenantId(), TenantContext.storeId(), me.id, "BATTLE-" + id);
        return Map.of("battle", battle, "tables", tables, "players", players, "myItemLogs", myItemLogs);
    }

    public Map<String, Object> seat(Long roomId, Integer seatNo) {
        if (roomId == null || seatNo == null || roomId <= 0 || seatNo <= 0) throw new BusinessException(com.somtop.common.api.ErrorCode.BAD_REQUEST, "桌位码无效");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT b.id AS battleId,b.name AS battleName,b.status,t.id AS tableId,t.table_name AS tableName,bp.seat_no AS seatNo,p.sid,p.name " +
                "FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id LEFT JOIN bt_battle_player bp ON bp.table_id=t.id AND bp.seat_no=? AND bp.status=1 AND bp.deleted_at IS NULL " +
                "LEFT JOIN as_player p ON p.id=bp.player_id WHERE t.room_id=? AND t.tenant_id=? AND t.store_id=? AND t.deleted_at IS NULL AND t.seat_count>=? AND b.status=1 AND b.deleted_at IS NULL ORDER BY b.id DESC LIMIT 1", seatNo, roomId, TenantContext.tenantId(), TenantContext.storeId(), seatNo);
        if (rows.isEmpty()) return Map.of("found", false);
        Map<String, Object> row = new HashMap<>(rows.get(0));
        row.put("found", true);
        row.put("occupied", row.get("sid") != null);
        return row;
    }

    public Map<String, Object> rank() {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), customerId = TenantContext.userId();
        PlayerEntity player = playerMapper.findByCustomer(tenantId, storeId, customerId);
        Map<String, Object> season = jdbc.queryForList("SELECT id,name,start_at AS startAt,end_at AS endAt FROM rk_season WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL ORDER BY id DESC LIMIT 1", tenantId, storeId)
                .stream().findFirst().orElse(Map.of());
        int score = 0;
        if (player != null && !season.isEmpty()) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT score FROM as_points_account WHERE tenant_id=? AND store_id=? AND player_id=? AND season_id=?", tenantId, storeId, player.id, season.get("id"));
            if (!rows.isEmpty()) score = ((Number) rows.get(0).get("score")).intValue();
        }
        List<Map<String, Object>> tiers = season.isEmpty() ? List.of() : jdbc.queryForList("SELECT id,name,min_score AS minScore,rebuy_chips AS rebuyChips FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=? ORDER BY min_score", tenantId, storeId, season.get("id"));
        List<Map<String, Object>> logs = player == null ? List.of() : jdbc.queryForList("SELECT source,score,created_at AS createdAt FROM rk_score_log WHERE tenant_id=? AND store_id=? AND player_id=? ORDER BY id DESC LIMIT 20", tenantId, storeId, player.id);
        Map<String, Object> tier = tierOf(tiers, score);
        List<Map<String, Object>> rewards = tier.get("id") == null ? List.of() : jdbc.queryForList(
                "SELECT r.reward_type AS rewardType,r.item_id AS itemId,i.name AS itemName,r.quantity FROM rk_tier_reward r LEFT JOIN it_item i ON i.id=r.item_id WHERE r.tenant_id=? AND r.store_id=? AND r.tier_id=? ORDER BY r.id",
                tenantId, storeId, tier.get("id"));
        return Map.of("season", season, "score", score, "tiers", tiers, "logs", logs, "tier", tier, "rewards", rewards);
    }

    public List<Map<String, Object>> rankings(String type, String period) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        LocalDate range = periodRange(period);
        if ("card".equalsIgnoreCase(type)) {
            if (range != null) {
                return enrichTiers(jdbc.queryForList("SELECT p.sid,p.name,COALESCE(SUM(l.change_qty),0) AS score FROM as_item_log l JOIN as_player p ON p.id=l.player_id " +
                        "WHERE l.tenant_id=? AND l.store_id=? AND l.item_id=1003 AND l.change_qty>0 AND l.deleted_at IS NULL AND l.created_at>=? GROUP BY p.id,p.sid,p.name ORDER BY score DESC,p.id LIMIT 20", tenantId, storeId, range), tenantId, storeId);
            }
            return enrichTiers(jdbc.queryForList("SELECT p.sid,p.name,COALESCE(SUM(b.remaining),0) AS score FROM as_item_batch b JOIN as_player p ON p.id=b.player_id " +
                    "WHERE b.tenant_id=? AND b.store_id=? AND b.item_id=1003 AND b.deleted_at IS NULL GROUP BY p.id,p.sid,p.name ORDER BY score DESC,p.id LIMIT 20", tenantId, storeId), tenantId, storeId);
        }
        if (range != null) {
            return enrichTiers(jdbc.queryForList("SELECT p.sid,p.name,COALESCE(SUM(l.score),0) AS score FROM rk_score_log l JOIN as_player p ON p.id=l.player_id " +
                    "WHERE l.tenant_id=? AND l.store_id=? AND l.deleted_at IS NULL AND l.created_at>=? GROUP BY p.id,p.sid,p.name ORDER BY score DESC,p.id LIMIT 20", tenantId, storeId, range), tenantId, storeId);
        }
        return enrichTiers(jdbc.queryForList("SELECT p.sid,p.name,a.score FROM as_points_account a JOIN as_player p ON p.id=a.player_id " +
                "WHERE a.tenant_id=? AND a.store_id=? AND a.season_id=1 ORDER BY a.score DESC,p.id LIMIT 20", tenantId, storeId), tenantId, storeId);
    }

    private List<Map<String, Object>> enrichTiers(List<Map<String, Object>> rows, Long tenantId, Long storeId) {
        List<Map<String, Object>> tiers = jdbc.queryForList("SELECT name,min_score AS minScore FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=1 ORDER BY min_score", tenantId, storeId);
        for (Map<String, Object> row : rows) {
            int score = row.get("score") == null ? 0 : ((Number) row.get("score")).intValue();
            String name = "未定级";
            for (Map<String, Object> t : tiers) if (score >= ((Number) t.get("minScore")).intValue()) name = String.valueOf(t.get("name"));
            row.put("tierName", name);
        }
        return rows;
    }

    private LocalDate periodRange(String period) {
        if (period == null) return null;
        if ("week".equalsIgnoreCase(period)) return LocalDate.now().with(DayOfWeek.MONDAY);
        if ("month".equalsIgnoreCase(period)) return LocalDate.now().withDayOfMonth(1);
        return null;
    }

    public Map<String, Object> profile() {
        Long customerId = TenantContext.userId();
        CustomerEntity customer = customerMapper.selectById(customerId);
        if (customer == null) throw new BusinessException(ErrorCode.NOT_FOUND, "顾客不存在");
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        Map<String, Object> result = new HashMap<>();
        result.put("customer", Map.of("id", customer.id, "phone", customer.phone, "nickname", customer.nickname, "avatarUrl", customer.avatarUrl == null ? "" : customer.avatarUrl));
        result.put("player", player == null ? Map.of() : Map.of("sid", player.sid, "name", player.name, "status", player.status));
        result.put("assets", player == null ? Map.of() : assetBrief(player));
        return result;
    }

    public void updateProfile(String nickname, String avatarUrl) {
        if (nickname == null || nickname.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称不能为空");
        jdbc.update("UPDATE id_customer SET nickname=?,avatar_url=?,updated_at=NOW(3) WHERE id=? AND tenant_id=?", nickname, avatarUrl, TenantContext.userId(), TenantContext.tenantId());
    }

    public Map<String, Object> logs(String type, int page, int pageSize) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) return Map.of("rows", List.of(), "type", type);
        List<?> rows = "item".equalsIgnoreCase(type) ? assetService.itemLogs(player.sid, page, pageSize) : assetService.walletLogs(player.sid, page, pageSize);
        return Map.of("rows", rows, "type", type);
    }

    private Map<String, Object> assetBrief(PlayerEntity player) {
        AssetSummary s = assetService.summary(player.sid);
        Set<Long> gameCardIds = new HashSet<>();
        for (Map<String, Object> row : jdbc.queryForList("SELECT config_json AS configJson FROM bt_template WHERE tenant_id=? AND store_id=? AND status=1 AND battle_type IN ('SNG','MTT') AND deleted_at IS NULL", TenantContext.tenantId(), TenantContext.storeId())) {
            try {
                JsonNode card = objectMapper.readTree(String.valueOf(row.get("configJson"))).path("gameCard").path("itemId");
                if (card.isIntegralNumber()) gameCardIds.add(card.asLong());
            } catch (Exception ignored) { /* Existing templates may have no game-card configuration. */ }
        }
        gameCardIds.addAll(jdbc.queryForList("SELECT DISTINCT c.comp_item_id FROM it_component c JOIN it_item p ON p.id=c.package_item_id AND p.tenant_id=c.tenant_id AND p.store_id=c.store_id WHERE c.tenant_id=? AND c.store_id=? AND c.comp_type='GAME_CARD' AND c.deleted_at IS NULL AND p.deleted_at IS NULL", Long.class, TenantContext.tenantId(), TenantContext.storeId()));
        long gameCardQty = s.itemBatches().stream().filter(b -> gameCardIds.contains(b.itemId))
                .mapToLong(b -> b.remaining == null ? 0 : b.remaining).sum();
        long drinkCardUnits = s.itemBatches().stream().filter(b -> "DRINK_CARD".equals(b.itemType))
                .mapToLong(b -> b.remaining == null ? 0 : b.remaining).sum();
        return Map.of("playerId", player.id, "sid", player.sid, "name", player.name,
                "principalCent", s.wallet().principalCent, "bonusCent", s.wallet().bonusCent,
                "debtCent", s.debts().stream().filter(d -> d.status == 0).mapToLong(d -> d.amountCent - d.paidCent).sum(),
                "itemCount", s.itemBatches().size(), "gameCardQty", gameCardQty, "drinkCardUnits", drinkCardUnits);
    }

    private Map<String, Object> tierOf(List<Map<String, Object>> tiers, int score) {
        Map<String, Object> current = Map.of("name", "未定级");
        for (Map<String, Object> t : tiers) {
            if (score >= ((Number) t.get("minScore")).intValue()) current = t;
        }
        return current;
    }

    private Map<String, Object> map(Map<String, Object> row) { return new LinkedHashMap<>(row); }
}
