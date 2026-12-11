package com.somtop.modules.rank.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class RankSystemService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    public RankSystemService(JdbcTemplate jdbc, ObjectMapper objectMapper, AuditService auditService) {
        this.jdbc = jdbc; this.objectMapper = objectMapper; this.auditService = auditService;
    }

    public Map<String, Object> system() {
        List<Map<String, Object>> seasons = jdbc.queryForList("SELECT * FROM rk_season WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY status DESC,start_at,id", tid(), sid());
        Map<String, Object> current = seasons.stream().filter(s -> ((Number) s.get("status")).intValue() == 1).findFirst().orElse(seasons.isEmpty() ? null : seasons.get(0));
        Map<String, Object> next = seasons.stream().filter(s -> current == null || !Objects.equals(s.get("id"), current.get("id"))).findFirst().orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> store = new LinkedHashMap<>();
        store.put("storeId", sid()); store.put("authorized", true); store.put("currentMode", "RANK"); store.put("pendingMode", "");
        store.put("currentSeasonId", current == null ? null : current.get("id")); store.put("nextSeasonId", next == null ? null : next.get("id"));
        out.put("store", store);
        Map<String, Object> currentOut = current == null ? null : season(current);
        Map<String, Object> nextOut = next == null ? null : season(next);
        out.put("currentSeason", currentOut);
        out.put("nextSeason", nextOut);
        List<Map<String, Object>> templates = jdbc.queryForList("SELECT id,name,model_id AS modelId,status FROM bt_template WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY model_id,id", tid(), sid());
        for (Map<String, Object> t : templates) t.put("enabled", ((Number) t.remove("status")).intValue() == 1);
        List<Map<String, Object>> defaultRules = new ArrayList<>();
        for (Map<String, Object> t : templates) defaultRules.add(defaultRule(((Number) t.get("id")).longValue()));
        if (currentOut != null && currentOut.get("templateRules") == null) currentOut.put("templateRules", defaultRules);
        if (nextOut != null && nextOut.get("templateRules") == null) nextOut.put("templateRules", defaultRules);
        out.put("templates", templates);
        return out;
    }

    private Map<String, Object> defaultRule(long templateId) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("templateId", templateId); r.put("streakEnabled", true); r.put("participationScore", 0);
        r.put("rebuyScore", 0); r.put("firstWinTopN", 3); r.put("firstWinScore", 0);
        r.put("placementScores", List.of(Map.of("rank",1,"score",0), Map.of("rank",2,"score",0), Map.of("rank",3,"score",0)));
        return r;
    }

    /** Staff view: current season points/tier/position for one player. */
    public Map<String, Object> playerRank(String sid) {
        List<Map<String, Object>> players = jdbc.queryForList(
                "SELECT id,sid,name FROM as_player WHERE tenant_id=? AND store_id=? AND sid=? AND deleted_at IS NULL",
                tid(), sid(), sid);
        if (players.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        long playerId = ((Number) players.get(0).get("id")).longValue();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("playerId", playerId);
        out.put("sid", sid);
        out.put("name", players.get(0).get("name"));
        List<Map<String, Object>> seasons = jdbc.queryForList(
                "SELECT id,name,start_at AS startAt,end_at AS endAt FROM rk_season WHERE tenant_id=? AND store_id=? " +
                        "AND status=1 AND deleted_at IS NULL ORDER BY id DESC LIMIT 1", tid(), sid());
        if (seasons.isEmpty()) {
            out.put("season", null); out.put("score", 0); out.put("tier", null); out.put("nextTier", null);
            out.put("position", null); out.put("totalPlayers", 0); out.put("pointsToNext", null); out.put("logs", List.of());
            return out;
        }
        Map<String, Object> season = seasons.get(0);
        long seasonId = ((Number) season.get("id")).longValue();
        List<Map<String, Object>> points = jdbc.queryForList(
                "SELECT score FROM as_points_account WHERE tenant_id=? AND store_id=? AND player_id=? AND season_id=?",
                tid(), sid(), playerId, seasonId);
        int score = points.isEmpty() ? 0 : ((Number) points.get(0).get("score")).intValue();
        List<Map<String, Object>> tiers = jdbc.queryForList(
                "SELECT id,tier_code AS tierCode,name,icon_url AS iconUrl,frame_url AS avatarFrameUrl,min_score AS minScore,sort " +
                        "FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=? AND deleted_at IS NULL ORDER BY min_score,sort,id",
                tid(), sid(), seasonId);
        Map<String, Object> tier = null, nextTier = null;
        for (Map<String, Object> t : tiers) {
            int min = ((Number) t.get("minScore")).intValue();
            if (min <= score) tier = t;
            else if (nextTier == null) nextTier = t;
        }
        List<Map<String, Object>> ranking = jdbc.queryForList(
                "SELECT a.player_id AS playerId,a.score FROM as_points_account a JOIN as_player p ON p.id=a.player_id " +
                        "AND p.tenant_id=a.tenant_id AND p.store_id=a.store_id WHERE a.tenant_id=? AND a.store_id=? " +
                        "AND a.season_id=? AND a.deleted_at IS NULL AND p.deleted_at IS NULL AND p.status=1 " +
                        "AND p.customer_id IS NOT NULL ORDER BY a.score DESC,a.player_id", tid(), sid(), seasonId);
        Integer position = null;
        for (int i = 0; i < ranking.size(); i++) {
            if (((Number) ranking.get(i).get("playerId")).longValue() == playerId) { position = i + 1; break; }
        }
        Integer nextGap = nextTier == null ? null : Math.max(0, ((Number) nextTier.get("minScore")).intValue() - score);
        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT source,score,created_at AS createdAt FROM rk_score_log WHERE tenant_id=? AND store_id=? " +
                        "AND player_id=? AND season_id=? AND deleted_at IS NULL ORDER BY id DESC LIMIT 20",
                tid(), sid(), playerId, seasonId);
        out.put("season", season); out.put("score", score); out.put("tier", tier);
        out.put("nextTier", nextTier); out.put("pointsToNext", nextGap);
        out.put("position", position); out.put("totalPlayers", ranking.size()); out.put("logs", logs);
        return out;
    }

    private Map<String, Object> season(Map<String, Object> s) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", s.get("id")); out.put("seasonName", s.get("name")); out.put("startAt", s.get("start_at")); out.put("endAt", s.get("end_at"));
        out.put("inheritEnabled", ((Number) s.get("inherit_ratio")).intValue() > 0); out.put("inheritPercent", s.get("inherit_ratio"));
        out.put("inheritCapTierCode", s.get("inherit_cap_tier_id"));
        JsonNode cfg = parse(s.get("config_json"));
        out.put("attendanceBonuses", cfg.has("attendanceBonuses") ? cfg.path("attendanceBonuses") : List.of());
        out.put("topThreeBonuses", cfg.has("topThreeBonuses") ? cfg.path("topThreeBonuses") : List.of());
        out.put("absenceDeductions", cfg.has("absenceDeductions") ? cfg.path("absenceDeductions") : List.of());
        if (cfg.has("templateRules")) out.put("templateRules", cfg.path("templateRules"));
        long seasonId = ((Number) s.get("id")).longValue();
        List<Map<String, Object>> tiers = jdbc.queryForList("SELECT id,tier_code AS tierCode,name,icon_url AS iconUrl,frame_url AS avatarFrameUrl,min_score AS thresholdScore,rebuy_chips AS rebuyExtraChips,sort FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=? AND deleted_at IS NULL ORDER BY sort,min_score,id", tid(), sid(), seasonId);
        for (Map<String, Object> t : tiers) {
            long tierId = ((Number) t.get("id")).longValue();
            List<Map<String, Object>> rewards = jdbc.queryForList("SELECT id,reward_type AS rewardType,item_id AS itemId,quantity AS count,expire_days AS expireDays FROM rk_tier_reward WHERE tenant_id=? AND store_id=? AND tier_id=? AND deleted_at IS NULL ORDER BY id", tid(), sid(), tierId);
            t.put("rewards", rewards);
        }
        out.put("tiers", tiers);
        return out;
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        Object rawSeason = body.get("season") instanceof Map ? body.get("season") : body;
        if (!(rawSeason instanceof Map<?, ?>)) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少赛季配置");
        @SuppressWarnings("unchecked") Map<String, Object> season = (Map<String, Object>) rawSeason;
        Long seasonId = season.get("id") == null ? null : Long.valueOf(String.valueOf(season.get("id")));
        if (seasonId == null) {
            String name = String.valueOf(season.getOrDefault("seasonName", "第 1 赛季"));
            seasonId = insert("INSERT INTO rk_season(tenant_id,store_id,name,start_at,end_at,status,inherit_ratio,inherit_cap_tier_id,config_json) VALUES(?,?,?,?,?,?,?,?,?)",
                    tid(), sid(), name, time(season.get("startAt")), time(season.get("endAt")), 0,
                    intv(season.get("inheritPercent"), 0), null, json(season));
        } else {
            int n = jdbc.update("UPDATE rk_season SET name=?,start_at=?,end_at=?,inherit_ratio=?,config_json=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=?",
                    String.valueOf(season.getOrDefault("seasonName", "赛季")), time(season.get("startAt")), time(season.get("endAt")),
                    intv(season.get("inheritPercent"), 0), json(season), seasonId, tid(), sid());
            if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "赛季不存在");
        }
        jdbc.update("DELETE FROM rk_tier_reward WHERE tenant_id=? AND store_id=? AND tier_id IN (SELECT id FROM rk_tier WHERE season_id=? AND tenant_id=? AND store_id=?)", tid(), sid(), seasonId, tid(), sid());
        jdbc.update("DELETE FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=?", tid(), sid(), seasonId);
        List<?> tiers = season.get("tiers") instanceof List<?> l ? l : List.of();
        int sort = 0;
        for (Object o : tiers) {
            if (!(o instanceof Map<?, ?> tm)) continue;
            Map<?, ?> t = tm;
            sort++;
            long tierId = insert("INSERT INTO rk_tier(tenant_id,store_id,season_id,tier_code,name,icon_url,frame_url,min_score,rebuy_chips,sort) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    tid(), sid(), seasonId, str(t, "tierCode", "tier-" + System.currentTimeMillis() + "-" + sort),
                    str(t, "name", "段位"), t.get("iconUrl"), t.get("avatarFrameUrl"),
                    intv(t.get("thresholdScore"), 0), intv(t.get("rebuyExtraChips"), 0), sort);
            if (t.get("rewards") instanceof List<?> rewards) for (Object ro : rewards) {
                if (!(ro instanceof Map<?, ?> rm)) continue;
                Map<?, ?> r = rm;
                insert("INSERT INTO rk_tier_reward(tenant_id,store_id,tier_id,reward_type,item_id,quantity,expire_days) VALUES(?,?,?,?,?,?,?)",
                        tid(), sid(), tierId, str(r, "rewardType", "TICKET"), r.get("itemId"), intv(r.get("count"), 1), intv(r.get("expireDays"), 0));
            }
        }
        auditService.record("RANK_SYSTEM_SAVE", "RANK", seasonId, 1, Map.of("name", String.valueOf(season.getOrDefault("seasonName", ""))));
        return system();
    }

    @Transactional
    public Map<String, Object> importDefaults(Long seasonId) {
        if (seasonId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少赛季");
        jdbc.update("DELETE FROM rk_tier_reward WHERE tenant_id=? AND store_id=? AND tier_id IN (SELECT id FROM rk_tier WHERE season_id=? AND tenant_id=? AND store_id=?)", tid(), sid(), seasonId, tid(), sid());
        jdbc.update("DELETE FROM rk_tier WHERE tenant_id=? AND store_id=? AND season_id=?", tid(), sid(), seasonId);
        for (int i = 1; i <= 42; i++) {
            insert("INSERT INTO rk_tier(tenant_id,store_id,season_id,tier_code,name,min_score,rebuy_chips,sort) VALUES(?,?,?,?,?,?,?,?)",
                    tid(), sid(), seasonId, "tier-default-" + i, "段位 " + String.format("%02d", i), (i - 1) * 30, 0, i);
        }
        return system();
    }

    @Transactional
    public Map<String, Object> syncNext() {
        Map<String, Object> data = system();
        Map<String, Object> current = (Map<String, Object>) data.get("currentSeason");
        if (current == null) throw new BusinessException(ErrorCode.NOT_FOUND, "当前赛季不存在");
        Map<String, Object> next = (Map<String, Object>) data.get("nextSeason");
        if (next == null || next.get("id") == null) {
            String name = "第 " + (((Number) current.get("id")).longValue() + 1) + " 赛季";
            long id = insert("INSERT INTO rk_season(tenant_id,store_id,name,start_at,end_at,status,inherit_ratio,config_json) VALUES(?,?,?,?,?,?,?,?)",
                    tid(), sid(), name, time(current.get("endAt")), time(current.get("endAt")), 0, 0, json(current));
            next = new LinkedHashMap<>(current); next.put("id", id); next.put("seasonName", name); next.put("startAt", current.get("endAt"));
        }
        Map<String, Object> body = new LinkedHashMap<>(); body.put("season", next);
        return save(body);
    }

    private long tid() { return TenantContext.tenantId(); }
    private long sid() { return TenantContext.storeId(); }
    private String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null || String.valueOf(v).isBlank() ? def : String.valueOf(v);
    }

    private int intv(Object o, int def) { try { return o == null ? def : Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return def; } }
    private Timestamp time(Object o) { if (o == null || String.valueOf(o).isBlank()) return null; return Timestamp.valueOf(String.valueOf(o).replace('T', ' ').length() == 16 ? String.valueOf(o).replace('T', ' ') + ":00" : String.valueOf(o).replace('T', ' ')); }
    private JsonNode parse(Object o) { try { return objectMapper.readTree(o == null ? "{}" : String.valueOf(o)); } catch (Exception e) { return objectMapper.createObjectNode(); } }
    private String json(Object o) { try { return objectMapper.writeValueAsString(o); } catch (Exception e) { return "{}"; } }
    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> { PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS); for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]); return ps; }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }
}
