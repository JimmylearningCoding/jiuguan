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
import com.somtop.modules.tenant.application.TenantBrandingService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final TenantBrandingService tenantBranding;

    public CustomerAppService(JdbcTemplate jdbc, PlayerMapper playerMapper, CustomerMapper customerMapper,
                              AssetService assetService, ObjectMapper objectMapper, TenantBrandingService tenantBranding) {
        this.jdbc = jdbc;
        this.playerMapper = playerMapper;
        this.customerMapper = customerMapper;
        this.assetService = assetService;
        this.objectMapper = objectMapper;
        this.tenantBranding = tenantBranding;
    }

    /** Public home for a signed-out customer. No assets, phone, SID or private ranking data is exposed. */
    public Map<String, Object> publicHome(Long storeId) {
        List<Map<String, Object>> stores = jdbc.queryForList(
                "SELECT id,tenant_id AS tenantId,name,address,logo_url AS logoUrl,banner_url AS bannerUrl FROM tn_store " +
                        "WHERE deleted_at IS NULL AND status<>0" + (storeId == null ? " ORDER BY id LIMIT 1" : " AND id=? LIMIT 1"),
                storeId == null ? new Object[]{} : new Object[]{storeId});
        if (stores.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在或未营业");
        Map<String, Object> store = new LinkedHashMap<>(stores.get(0));
        Long tenantId = ((Number) store.remove("tenantId")).longValue();
        Long id = ((Number) store.get("id")).longValue();
        String brandName = tenantBranding.brandName(tenantId);
        List<Map<String, Object>> notices = activityPosters(tenantId, id, true);
        List<Map<String, Object>> battles = jdbc.queryForList(
                "SELECT b.id,b.name,b.status,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime," +
                        "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL) AS playerCount," +
                        "(SELECT COUNT(1) FROM bt_battle_table t WHERE t.battle_id=b.id AND t.deleted_at IS NULL) AS tableCount " +
                        "FROM bt_battle b WHERE b.tenant_id=? AND b.store_id=? AND b.status IN (0,1,2) AND b.deleted_at IS NULL " +
                        "AND JSON_EXTRACT(b.snapshot_json,'$.config.gameCard.itemId') IS NOT NULL ORDER BY b.id DESC",
                tenantId, id);
        return Map.of("store", store, "brandName", brandName, "notices", notices, "battles", battles, "assets", Map.of(),
                "topRanking", List.of(), "public", true);
    }

    private List<Map<String, Object>> activityPosters(Long tenantId, Long storeId, boolean publicHome) {
        return jdbc.queryForList(
                "SELECT id,title,TRIM(image_url) AS imageUrl FROM mk_notice WHERE tenant_id=? AND store_id=? " +
                        "AND enabled=1 AND deleted_at IS NULL AND (expire_at IS NULL OR expire_at>NOW(3)) " +
                        "AND TRIM(image_url)<>'' ORDER BY sort,id" + (publicHome ? " LIMIT 20" : ""),
                tenantId, storeId);
    }

    public Map<String, Object> publicBooth(Long storeId, Long boothId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id,b.booth_no AS boothNo,b.name,b.store_id AS storeId FROM bt_booth b " +
                        "JOIN tn_store s ON s.id=b.store_id AND s.tenant_id=b.tenant_id " +
                        "WHERE b.id=? AND b.store_id=? AND b.status=1 AND b.deleted_at IS NULL " +
                        "AND s.status<>0 AND s.deleted_at IS NULL", boothId, storeId);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "吧台或卡座不存在或已停用");
        return rows.get(0);
    }

    /** Public selectable delivery locations for the signed-out customer ordering page. */
    public Map<String, Object> publicDeliveryLocations(Long storeId) {
        List<Map<String, Object>> stores = jdbc.queryForList(
                "SELECT id,tenant_id AS tenantId FROM tn_store WHERE deleted_at IS NULL AND status<>0" +
                        (storeId == null ? " ORDER BY id LIMIT 1" : " AND id=? LIMIT 1"),
                storeId == null ? new Object[]{} : new Object[]{storeId});
        if (stores.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在或未营业");
        Long tenantId = ((Number) stores.get(0).get("tenantId")).longValue();
        Long id = ((Number) stores.get(0).get("id")).longValue();
        List<Map<String, Object>> tables = jdbc.queryForList(
                "SELECT id,table_no AS tableNo,name,seat_count AS seatCount FROM bt_room " +
                        "WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL ORDER BY table_no,id",
                tenantId, id);
        List<Map<String, Object>> booths = jdbc.queryForList(
                "SELECT id,booth_no AS boothNo,name FROM bt_booth " +
                        "WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL ORDER BY booth_no,id",
                tenantId, id);
        return Map.of("tables", tables, "booths", booths);
    }

    /** Public room/table overview for the customer battles page; no SID/phone/private data. */
    public Map<String, Object> publicBattleRooms(Long storeId) {
        List<Map<String, Object>> stores = jdbc.queryForList(
                "SELECT id,tenant_id AS tenantId,name FROM tn_store WHERE deleted_at IS NULL AND status<>0" +
                        (storeId == null ? " ORDER BY id LIMIT 1" : " AND id=? LIMIT 1"),
                storeId == null ? new Object[]{} : new Object[]{storeId});
        if (stores.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在或未营业");
        Map<String, Object> store = stores.get(0);
        Long tenantId = ((Number) store.get("tenantId")).longValue();
        Long id = ((Number) store.get("id")).longValue();
        List<Map<String, Object>> rooms = jdbc.queryForList(
                "SELECT id,name,seat_count AS seatCount FROM bt_room WHERE tenant_id=? AND store_id=? " +
                        "AND status=1 AND deleted_at IS NULL ORDER BY table_no,id", tenantId, id);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> room : rooms) {
            Map<String, Object> item = new LinkedHashMap<>();
            Long roomId = ((Number) room.get("id")).longValue();
            int seatCount = ((Number) room.get("seatCount")).intValue();
            item.put("roomId", roomId);
            item.put("roomName", room.get("name"));
            item.put("seatCount", seatCount);
            List<Map<String, Object>> battleRows = jdbc.queryForList(
                    "SELECT b.id AS battleId,b.name AS battleName,b.status AS battleStatus,t.id AS tableId,t.table_name AS tableName " +
                            "FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id AND b.tenant_id=t.tenant_id AND b.store_id=t.store_id " +
                            "WHERE t.room_id=? AND t.tenant_id=? AND t.store_id=? AND t.deleted_at IS NULL AND t.closed_at IS NULL AND b.deleted_at IS NULL " +
                            "AND b.status IN (0,1,2) ORDER BY b.id DESC LIMIT 1", roomId, tenantId, id);
            List<Map<String, Object>> seats = new ArrayList<>();
            if (battleRows.isEmpty()) {
                item.put("status", "IDLE");
                item.put("battleId", null); item.put("battleName", null); item.put("battleStatus", null); item.put("tableId", null);
                item.put("playerCount", 0); item.put("emptySeats", seatCount);
            } else {
                Map<String, Object> b = battleRows.get(0);
                Long battleId = ((Number) b.get("battleId")).longValue();
                Long tableId = ((Number) b.get("tableId")).longValue();
                List<Map<String, Object>> seated = jdbc.queryForList(
                        "SELECT bp.seat_no AS seatNo,bp.status,p.name,p.avatar_url AS avatarUrl FROM bt_battle_player bp " +
                                "JOIN as_player p ON p.id=bp.player_id AND p.tenant_id=bp.tenant_id AND p.store_id=bp.store_id " +
                                "WHERE bp.table_id=? AND bp.tenant_id=? AND bp.store_id=? AND bp.seat_no IS NOT NULL AND bp.status IN (1,5) AND bp.deleted_at IS NULL",
                        tableId, tenantId, id);
                Map<Integer, Map<String, Object>> bySeat = new HashMap<>();
                for (Map<String, Object> p : seated) bySeat.put(((Number) p.get("seatNo")).intValue(), p);
                for (int n = 1; n <= seatCount; n++) {
                    Map<String, Object> p = bySeat.get(n);
                    Map<String, Object> seat = new LinkedHashMap<>();
                    seat.put("seatNo", n);
                    seat.put("status", p == null ? "EMPTY" : ((Number) p.get("status")).intValue() == 5 ? "PENDING" : "OCCUPIED");
                    seat.put("playerName", p == null ? null : p.get("name"));
                    seat.put("avatarUrl", p == null ? null : p.get("avatarUrl"));
                    seats.add(seat);
                }
                item.put("status", "ACTIVE");
                item.put("battleId", battleId); item.put("battleName", b.get("battleName"));
                item.put("battleStatus", b.get("battleStatus")); item.put("tableId", tableId);
                item.put("tableName", b.get("tableName")); item.put("playerCount", seated.size());
                item.put("emptySeats", Math.max(0, seatCount - seated.size()));
            }
            item.put("seats", seats);
            result.add(item);
        }
        return Map.of("store", Map.of("id", id, "name", store.get("name")), "rooms", result);
    }

    public Map<String, Object> home() {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), customerId = TenantContext.userId();
        Map<String, Object> store = map(jdbc.queryForMap("SELECT id,name,address,logo_url AS logoUrl,banner_url AS bannerUrl FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", storeId, tenantId));
        PlayerEntity player = playerMapper.findByCustomer(tenantId, storeId, customerId);
        Map<String, Object> assets = player == null ? Map.of() : assetBrief(player);
        List<Map<String, Object>> notices = activityPosters(tenantId, storeId, false);
        List<Map<String, Object>> battles = battles();
        List<Map<String, Object>> top = rankings("rank", "all");
        return Map.of("store", store, "brandName", tenantBranding.brandName(tenantId), "assets", assets, "notices", notices,
                "battles", battles.subList(0, Math.min(3, battles.size())), "topRanking", top.subList(0, Math.min(3, top.size())));
    }

    public List<Map<String, Object>> stores() {
        return jdbc.queryForList("SELECT id,name,address,logo_url AS logoUrl,status FROM tn_store WHERE tenant_id=? AND deleted_at IS NULL AND status<>0 ORDER BY id", TenantContext.tenantId());
    }

    public List<Map<String, Object>> battles() {
        return jdbc.queryForList("SELECT b.id,b.name,b.status,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime," +
                "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL) AS playerCount," +
                "(SELECT COUNT(1) FROM bt_battle_table t WHERE t.battle_id=b.id AND t.deleted_at IS NULL) AS tableCount " +
                "FROM bt_battle b WHERE b.tenant_id=? AND b.store_id=? AND b.status IN (0,1,2) AND b.deleted_at IS NULL " +
                "ORDER BY b.id DESC", TenantContext.tenantId(), TenantContext.storeId());
    }

    /** The current table code takes precedence over any previously scanned booth code. */
    public Map<String, Object> currentSeat() {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) return Map.of();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT b.id AS battleId,b.name AS battleName,t.id AS tableId,t.table_name AS tableName," +
                "bp.seat_no AS seatNo,bp.status,b.status AS battleStatus,bp.id AS battlePlayerId,bp.chips,bp.rebuy_count AS rebuyCount," +
                "CAST(JSON_UNQUOTE(JSON_EXTRACT(b.snapshot_json,'$.config.gameCard.itemId')) AS UNSIGNED) AS gameCardItemId," +
                "CASE WHEN bp.status=5 THEN " +
                "GREATEST(0,TIMESTAMPDIFF(SECOND,NOW(3),DATE_ADD(bp.seated_at, INTERVAL 300 SECOND))) " +
                "ELSE NULL END AS pendingSeconds FROM bt_battle_player bp " +
                "JOIN bt_battle b ON b.id=bp.battle_id AND b.tenant_id=bp.tenant_id AND b.store_id=bp.store_id " +
                "JOIN bt_battle_table t ON t.id=bp.table_id AND t.tenant_id=bp.tenant_id AND t.store_id=bp.store_id " +
                "WHERE bp.tenant_id=? AND bp.store_id=? AND bp.player_id=? AND bp.status IN (1,5) " +
                "AND bp.deleted_at IS NULL AND b.deleted_at IS NULL AND b.status IN (1,2) " +
                "AND (bp.status=1 OR bp.seated_at>DATE_SUB(NOW(3), INTERVAL 300 SECOND)) " +
                "ORDER BY bp.status=1 DESC,bp.id DESC LIMIT 1",
                TenantContext.tenantId(), TenantContext.storeId(), player.id);
        return rows.isEmpty() ? Map.of() : map(rows.get(0));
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
        List<Map<String, Object>> tables = jdbc.queryForList("SELECT id,room_id AS roomId,table_name AS tableName,seat_count AS seatCount,closed_at AS closedAt FROM bt_battle_table WHERE battle_id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY id", id, TenantContext.tenantId(), TenantContext.storeId());
        List<Map<String, Object>> players = jdbc.queryForList("SELECT p.name,bp.table_id AS tableId,bp.seat_no AS seatNo,bp.status,bp.ticket_status AS ticketStatus,(p.customer_id=?) AS isMe," +
                "CASE WHEN p.customer_id=? THEN bp.chips END AS chips,CASE WHEN p.customer_id=? THEN bp.rebuy_count END AS rebuyCount," +
                "CASE WHEN p.customer_id=? THEN bp.add_on_count END AS addOnCount,CASE WHEN p.customer_id=? THEN bp.rank_no END AS rankNo," +
                "CASE WHEN p.customer_id=? AND bp.status=5 THEN GREATEST(0,TIMESTAMPDIFF(SECOND,NOW(3),DATE_ADD(bp.seated_at, INTERVAL 300 SECOND))) END AS pendingSeconds " +
                "FROM bt_battle_player bp JOIN as_player p ON p.id=bp.player_id " +
                "WHERE bp.battle_id=? AND bp.tenant_id=? AND bp.store_id=? AND bp.deleted_at IS NULL ORDER BY bp.id",
                TenantContext.userId(), TenantContext.userId(), TenantContext.userId(), TenantContext.userId(), TenantContext.userId(), TenantContext.userId(),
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
        PlayerEntity me = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        long myPlayerId = me == null ? -1L : me.id;
        List<Map<String, Object>> planned = jdbc.queryForList("SELECT dest.room_id AS roomId,dest.table_name AS tableName " +
                        "FROM bt_mtt_move_plan mp JOIN bt_battle b ON b.id=mp.battle_id " +
                        "JOIN bt_battle_table dest ON dest.id=mp.to_table_id " +
                        "WHERE mp.tenant_id=? AND mp.store_id=? AND mp.player_id=? AND mp.status='PENDING' " +
                        "AND b.status=2 AND b.deleted_at IS NULL AND dest.closed_at IS NULL " +
                        "ORDER BY mp.id DESC LIMIT 1", TenantContext.tenantId(), TenantContext.storeId(), myPlayerId);
        if (!planned.isEmpty() && !roomId.equals(((Number) planned.get(0).get("roomId")).longValue()))
            return Map.of("found", false, "moveHint", "店长安排你前往" + planned.get(0).get("tableName") + "，请扫描该桌空座码");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT b.id AS battleId,b.name AS battleName,b.status,t.id AS tableId,t.table_name AS tableName,bp.seat_no AS seatNo,bp.id AS occupancyId,p.name " +
                "FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id LEFT JOIN bt_battle_player bp ON bp.table_id=t.id AND bp.seat_no=? AND bp.status IN (1,5) AND bp.deleted_at IS NULL " +
                "LEFT JOIN as_player p ON p.id=bp.player_id WHERE t.room_id=? AND t.tenant_id=? AND t.store_id=? AND t.deleted_at IS NULL AND t.closed_at IS NULL AND t.seat_count>=? " +
                "AND (b.status=1 OR (b.status=2 AND (JSON_EXTRACT(b.snapshot_json,'$.config.liveEventRules.allowLateSeat')=true OR EXISTS (SELECT 1 FROM bt_mtt_move_plan mp WHERE mp.tenant_id=b.tenant_id " +
                "AND mp.store_id=b.store_id AND mp.battle_id=b.id AND mp.player_id=? AND mp.to_table_id=t.id AND mp.status='PENDING')))) " +
                "AND b.deleted_at IS NULL ORDER BY b.status=2 DESC,b.id DESC LIMIT 1", seatNo, roomId, TenantContext.tenantId(), TenantContext.storeId(), seatNo, myPlayerId);
        if (rows.isEmpty()) return planned.isEmpty() ? Map.of("found", false)
                : Map.of("found", false, "moveHint", "请扫描" + planned.get(0).get("tableName") + "的有效空座码");
        Map<String, Object> row = new HashMap<>(rows.get(0));
        row.remove("occupancyId");
        row.put("found", true);
        row.put("occupied", rows.get(0).get("occupancyId") != null);
        row.put("moveAllowed", !planned.isEmpty() && ((Number) row.get("status")).intValue() == 2);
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
        List<Map<String, Object>> logs = player == null || season.isEmpty() ? List.of() : jdbc.queryForList("SELECT source,score,created_at AS createdAt FROM rk_score_log WHERE tenant_id=? AND store_id=? AND player_id=? AND season_id=? AND deleted_at IS NULL ORDER BY id DESC LIMIT 20", tenantId, storeId, player.id, season.get("id"));
        Map<String, Object> tier = tierOf(tiers, score);
        List<Map<String, Object>> rewards = tier.get("id") == null ? List.of() : jdbc.queryForList(
                "SELECT r.reward_type AS rewardType,r.item_id AS itemId,i.name AS itemName,r.quantity FROM rk_tier_reward r LEFT JOIN it_item i ON i.id=r.item_id WHERE r.tenant_id=? AND r.store_id=? AND r.tier_id=? ORDER BY r.id",
                tenantId, storeId, tier.get("id"));
        return Map.of("season", season, "score", score, "tiers", tiers, "logs", logs, "tier", tier, "rewards", rewards);
    }

    public List<Map<String, Object>> rankings(String type, String period) {
        return rankings(type, period, true);
    }

    public List<Map<String, Object>> rankingsForAdmin(String type, String period) {
        return rankings(type, period, false);
    }

    private List<Map<String, Object>> rankings(String type, String period, boolean publicView) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        List<Long> seasons = jdbc.queryForList("SELECT id FROM rk_season WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL ORDER BY id DESC LIMIT 1", Long.class, tenantId, storeId);
        LocalDate range = periodRange(period);
        if (seasons.isEmpty()) return List.of();
        long seasonId = seasons.get(0);
        List<Map<String, Object>> rows;
        if ("card".equalsIgnoreCase(type)) {
            rows = jdbc.queryForList("SELECT p.customer_id AS customerId,p.sid,p.name,COALESCE(SUM(l.change_qty),0) AS score FROM as_item_log l JOIN as_player p ON p.id=l.player_id AND p.tenant_id=l.tenant_id AND p.store_id=l.store_id JOIN it_item i ON i.id=l.item_id AND i.tenant_id=l.tenant_id AND i.store_id=l.store_id " +
                    "WHERE l.tenant_id=? AND l.store_id=? AND i.item_type='DRINK_CARD' AND l.change_qty>0 AND l.deleted_at IS NULL AND p.deleted_at IS NULL AND l.created_at>=? AND l.created_at<? GROUP BY p.id,p.customer_id,p.sid,p.name ORDER BY score DESC,p.id", tenantId, storeId, range != null ? range : seasonStart(seasonId), LocalDate.now().plusDays(1));
        } else if (range != null) {
            rows = jdbc.queryForList("SELECT p.customer_id AS customerId,p.sid,p.name,COALESCE(SUM(l.score),0) AS score FROM rk_score_log l JOIN as_player p ON p.id=l.player_id AND p.tenant_id=l.tenant_id AND p.store_id=l.store_id " +
                    "WHERE l.tenant_id=? AND l.store_id=? AND l.season_id=? AND l.deleted_at IS NULL AND p.deleted_at IS NULL AND l.created_at>=? GROUP BY p.id,p.customer_id,p.sid,p.name ORDER BY score DESC,p.id", tenantId, storeId, seasonId, range);
        } else {
            rows = jdbc.queryForList("SELECT p.customer_id AS customerId,p.sid,p.name,a.score FROM as_points_account a JOIN as_player p ON p.id=a.player_id AND p.tenant_id=a.tenant_id AND p.store_id=a.store_id " +
                    "WHERE a.tenant_id=? AND a.store_id=? AND a.season_id=? AND p.deleted_at IS NULL AND p.status=1 AND p.customer_id IS NOT NULL ORDER BY a.score DESC,p.id", tenantId, storeId, seasonId);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        List<Map<String, Object>> tiers = jdbc.queryForList("SELECT name,min_score AS minScore FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=? AND deleted_at IS NULL ORDER BY min_score", tenantId, storeId, seasonId);
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            boolean self = row.get("customerId") instanceof Number customerId && customerId.longValue() == TenantContext.userId();
            if (i >= 20 && (!publicView || !self)) continue;
            int score = ((Number) row.get("score")).intValue();
            String tierName = "未定级";
            for (Map<String, Object> tier : tiers) if (score >= ((Number) tier.get("minScore")).intValue()) tierName = String.valueOf(tier.get("name"));
            String displayName = String.valueOf(row.get("name"));
            if (publicView && !self) displayName = displayName.isEmpty() ? "匿名玩家" : displayName.substring(0, 1) + "**";
            Map<String, Object> view = new LinkedHashMap<>(Map.of("name", displayName, "score", score, "position", i + 1, "isMe", self, "tierName", tierName));
            if (!publicView) view.put("sid", row.get("sid"));
            result.add(view);
        }
        return result;
    }

    private LocalDate seasonStart(long seasonId) {
        return jdbc.queryForObject("SELECT DATE(start_at) FROM rk_season WHERE id=? AND tenant_id=? AND store_id=?", LocalDate.class, seasonId, TenantContext.tenantId(), TenantContext.storeId());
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

    @Transactional
    public void updateProfile(String nickname, String avatarUrl) {
        if (nickname == null || nickname.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称不能为空");
        String displayName = nickname.trim();
        if (displayName.length() > 20) throw new BusinessException(ErrorCode.BAD_REQUEST, "昵称不能超过 20 个字符");
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId(), customerId = TenantContext.userId();
        int updated = jdbc.update("UPDATE id_customer SET nickname=?,avatar_url=?,updated_at=NOW(3) WHERE id=? AND tenant_id=?",
                displayName, avatarUrl, customerId, tenantId);
        if (updated == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "顾客不存在");
        jdbc.update("UPDATE as_player SET name=?,avatar_url=?,updated_at=NOW(3) " +
                        "WHERE tenant_id=? AND store_id=? AND customer_id=? AND deleted_at IS NULL",
                displayName, avatarUrl, tenantId, storeId, customerId);
    }

    public Map<String, Object> logs(String type, int page, int pageSize) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) return Map.of("rows", List.of(), "type", type);
        boolean byCard = "GAME_CARD".equals(type) || "DRINK_CARD".equals(type);
        if (!byCard && !"item".equalsIgnoreCase(type)) {
            return Map.of("rows", assetService.walletLogs(player.sid, page, pageSize), "type", type);
        }
        int size = Math.max(1, Math.min(100, pageSize));
        long offset = (long) (Math.max(1, page) - 1) * size;
        String sql = "SELECT l.id,l.item_id AS itemId,i.name AS itemName,i.item_type AS itemType," +
                "CASE WHEN i.item_type='DRINK_CARD' THEN 'DRINK_CARD' WHEN i.item_type='GAME_CARD' THEN 'GAME_CARD' WHEN EXISTS (SELECT 1 FROM it_component c WHERE c.tenant_id=l.tenant_id AND c.store_id=l.store_id AND c.comp_item_id=l.item_id AND c.comp_type='GAME_CARD' AND c.deleted_at IS NULL) OR l.biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON') THEN 'GAME_CARD' ELSE 'LEGACY' END AS cardKind," +
                "l.change_qty AS changeQty,l.biz_type AS bizType,l.remark,l.created_at AS createdAt FROM as_item_log l JOIN it_item i ON i.id=l.item_id AND i.tenant_id=l.tenant_id AND i.store_id=l.store_id WHERE l.tenant_id=? AND l.store_id=? AND l.player_id=? AND l.deleted_at IS NULL";
        List<Object> params = new ArrayList<>(List.of(TenantContext.tenantId(), TenantContext.storeId(), player.id));
        if (byCard) {
            sql += " HAVING cardKind = ?";
            params.add(type);
        }
        params.add(byCard ? size + 1 : size);
        params.add(offset);
        var rows = jdbc.queryForList(sql + " ORDER BY l.id DESC LIMIT ? OFFSET ?", params.toArray());
        boolean hasMore = rows.size() > size;
        return Map.of("rows", hasMore ? rows.subList(0, size) : rows, "type", type, "hasMore", hasMore);
    }

    public List<Map<String, Object>> journey() {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) return List.of();
        return jdbc.queryForList("SELECT b.id AS battleId,b.name,b.status,b.start_time AS startTime,b.settled_at AS settledAt,bp.status AS playerStatus,bp.rank_no AS rankNo,bp.rebuy_count AS rebuyCount,bp.add_on_count AS addOnCount FROM bt_battle_player bp JOIN bt_battle b ON b.id=bp.battle_id AND b.tenant_id=bp.tenant_id AND b.store_id=bp.store_id WHERE bp.tenant_id=? AND bp.store_id=? AND bp.player_id=? AND bp.deleted_at IS NULL AND b.deleted_at IS NULL ORDER BY bp.id DESC LIMIT 100", TenantContext.tenantId(), TenantContext.storeId(), player.id);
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
        gameCardIds.addAll(jdbc.queryForList("SELECT id FROM it_item WHERE tenant_id=? AND store_id=? AND item_type='GAME_CARD' AND deleted_at IS NULL", Long.class, TenantContext.tenantId(), TenantContext.storeId()));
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
