package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class BattleClockDisplayService {
    public record Snapshot(String storeName, String roomName, String battleName, String status,
                           BattleClockService.State clock, Stats stats, List<String> destinations, long sampledAtMs) {}
    public record Stats(long remaining, long entries, long chips, Long average, long rebuys, long addOns) {}

    private final JdbcTemplate jdbc;
    private final MembershipMapper memberships;
    private final BattleClockService clock;
    private final ObjectMapper json;
    private final SecureRandom random = new SecureRandom();

    public BattleClockDisplayService(JdbcTemplate jdbc, MembershipMapper memberships,
                                    BattleClockService clock, ObjectMapper json) {
        this.jdbc = jdbc;
        this.memberships = memberships;
        this.clock = clock;
        this.json = json;
    }

    @Transactional
    public String link(long roomId, boolean rotate) {
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId(), user = TenantContext.userId();
        if (tenant == null || store == null || user == null ||
                memberships.listByUser(tenant, user).stream().noneMatch(m -> Objects.equals(m.storeId, store)
                        && ("MANAGER".equals(m.roleKey) || "OWNER".equals(m.roleKey)))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅店长或老板可管理电视链接");
        }
        if (jdbc.queryForList("""
                SELECT id FROM bt_room WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL FOR UPDATE
                """, roomId, tenant, store).isEmpty()) throw missing();
        var existing = jdbc.queryForList(
                "SELECT token FROM bt_battle_clock_display WHERE room_id=? AND tenant_id=? AND store_id=?",
                String.class, roomId, tenant, store);
        if (!rotate && !existing.isEmpty()) return existing.get(0);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (existing.isEmpty()) {
            jdbc.update("INSERT INTO bt_battle_clock_display(room_id,tenant_id,store_id,token) VALUES(?,?,?,?)",
                    roomId, tenant, store, token);
        } else {
            jdbc.update("UPDATE bt_battle_clock_display SET token=? WHERE room_id=? AND tenant_id=? AND store_id=?",
                    token, roomId, tenant, store);
        }
        return token;
    }

    @Transactional(readOnly = true)
    public Snapshot snapshot(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw missing();
        var rooms = jdbc.queryForList("""
                SELECT r.id,r.tenant_id,r.store_id,r.name AS room_name,s.name AS store_name
                FROM bt_battle_clock_display d
                JOIN bt_room r ON r.id=d.room_id AND r.tenant_id=d.tenant_id AND r.store_id=d.store_id
                JOIN tn_store s ON s.id=r.store_id AND s.tenant_id=r.tenant_id
                WHERE d.token=? AND r.deleted_at IS NULL AND s.deleted_at IS NULL
                """, token);
        if (rooms.isEmpty()) throw missing();
        var room = rooms.get(0);
        long tenant = num(room, "tenant_id"), store = num(room, "store_id");
        String storeName = (String) room.get("store_name"), roomName = (String) room.get("room_name");
        var battles = jdbc.queryForList("""
                SELECT b.id,b.name,b.status,b.snapshot_json,t.id AS table_id,t.closed_at
                FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id
                    AND b.tenant_id=t.tenant_id AND b.store_id=t.store_id
                WHERE t.room_id=? AND t.tenant_id=? AND t.store_id=?
                  AND t.deleted_at IS NULL AND b.deleted_at IS NULL
                ORDER BY (b.status IN (0,1,2) AND t.closed_at IS NULL) DESC, b.id DESC LIMIT 1
                """, num(room, "id"), tenant, store);
        if (battles.isEmpty()) return new Snapshot(storeName, roomName, null, "WAITING", null, null, List.of(), System.currentTimeMillis());
        var battle = battles.get(0);
        long id = num(battle, "id");
        String name = (String) battle.get("name");
        if (num(battle, "status") >= 3)
            return new Snapshot(storeName, roomName, name, "ENDED", null, null, List.of(), System.currentTimeMillis());
        if (battle.get("closed_at") != null) {
            var destinations = jdbc.queryForList("""
                    SELECT DISTINCT t.table_name FROM bt_mtt_move_plan p
                    JOIN bt_battle_table t ON t.id=p.to_table_id AND t.battle_id=p.battle_id
                        AND t.tenant_id=p.tenant_id AND t.store_id=p.store_id
                    WHERE p.battle_id=? AND p.tenant_id=? AND p.store_id=? AND p.from_table_id=?
                      AND p.status='COMPLETED' AND t.deleted_at IS NULL AND t.closed_at IS NULL
                    ORDER BY t.table_name
                    """, String.class, id, tenant, store, num(battle, "table_id"));
            return new Snapshot(storeName, roomName, name, "MOVED", null, null, destinations, System.currentTimeMillis());
        }
        TenantInfo previous = TenantContext.get();
        try {
            TenantContext.set(new TenantInfo(tenant, store, 0L, "clock-display", null));
            var state = clock.state(id);
            long sampledAt = System.currentTimeMillis();
            return new Snapshot(storeName, roomName, name, "BATTLE", state,
                    stats(id, tenant, store, (String) battle.get("snapshot_json")), List.of(), sampledAt);
        } finally {
            if (previous == null) TenantContext.clear();
            else TenantContext.set(previous);
        }
    }

    private Stats stats(long id, long tenant, long store, String snapshot) {
        JsonNode config;
        try {
            config = json.readTree(snapshot).path("config");
        } catch (IOException e) {
            throw new IllegalStateException("Invalid battle snapshot", e);
        }
        JsonNode chipsConfig = config.path("chipConfig");
        long initial = config.path("gameCard").isObject()
                ? chipsConfig.path("initial").asLong() : config.path("startingChips").asLong();
        boolean tiered = RebuySchedule.tiered(config);
        String issued = tiered ? """
                , COALESCE(SUM((SELECT SUM(CAST(JSON_UNQUOTE(JSON_EXTRACT(a.payload_json, '$.chipsAdded')) AS SIGNED))
                    FROM bt_battle_action a
                    WHERE a.tenant_id=p.tenant_id AND a.store_id=p.store_id AND a.battle_id=p.battle_id
                      AND a.player_id=p.player_id AND a.action_type='REBUY' AND a.deleted_at IS NULL)),0) AS issued_rebuys
                """ : "";
        var counts = jdbc.queryForMap("""
                SELECT COUNT(*) AS entries,
                    COALESCE(SUM(CASE WHEN status IN (0,1) THEN 1 ELSE 0 END),0) AS remaining,
                    COALESCE(SUM(rebuy_count),0) AS rebuys, COALESCE(SUM(add_on_count),0) AS addons
                """ + issued + """
                FROM bt_battle_player p
                WHERE battle_id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL AND status IN (0,1,2)
                """, id, tenant, store);
        long entries = num(counts, "entries"), remaining = num(counts, "remaining");
        long rebuys = num(counts, "rebuys"), addOns = num(counts, "addons");
        long rebuyChips = tiered ? num(counts, "issued_rebuys") : rebuys * chipsConfig.path("rebuyChips").asLong();
        long chips = entries * initial + rebuyChips
                + addOns * chipsConfig.path("addOnChips").asLong();
        return new Stats(remaining, entries, chips, remaining == 0 ? null : chips / remaining, rebuys, addOns);
    }

    private static long num(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static BusinessException missing() {
        return new BusinessException(ErrorCode.NOT_FOUND, "牌桌或电视链接已失效");
    }
}
