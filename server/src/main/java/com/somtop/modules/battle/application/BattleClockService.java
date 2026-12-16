package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** One server-owned clock per battle. Time is derived from persisted anchors, never written per second. */
@Service
public class BattleClockService {
    public record Stage(String kind, int level, int durationSeconds, long smallBlind, long bigBlind, long ante) {}
    public record State(Long battleId, String phase, int stageIndex, int remainingSeconds,
                        Stage current, Stage next, int totalStages, long remainingMs, long revision) {}
    private record Position(int stageIndex, long remainingMs, boolean paused) {
        int remainingSeconds() { return (int) ((remainingMs + 999) / 1000); }
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final MembershipMapper memberships;
    private final AuditService audit;

    public BattleClockService(JdbcTemplate jdbc, ObjectMapper json, MembershipMapper memberships, AuditService audit) {
        this.jdbc = jdbc;
        this.json = json;
        this.memberships = memberships;
        this.audit = audit;
    }

    public State state(Long battleId) {
        Map<String, Object> battle = battle(battleId, false);
        List<Stage> stages = stages(battle);
        if (stages.isEmpty()) return new State(battleId, "UNCONFIGURED", 0, 0, null, null, 0, 0, 0);
        int status = number(battle.get("status"));
        if (status == 4) return new State(battleId, "VOID", 0, 0, null, null, stages.size(), 0, 0);
        if (status < 2) return new State(battleId, "NOT_STARTED", 0, stages.get(0).durationSeconds(),
                stages.get(0), stages.size() > 1 ? stages.get(1) : null, stages.size(), stages.get(0).durationSeconds() * 1000L, 0);
        Map<String, Object> row = clockRow(battleId, false);
        Position position = position(row, stages, startedAt(battle), effectiveNow(battle));
        return response(battleId, stages, position, status >= 3, revision(row));
    }

    public void requireBeforeCutoff(Long battleId, int cutoffLevel) {
        if (cutoffLevel <= 0) return;
        State current = state(battleId);
        if ("UNCONFIGURED".equals(current.phase()) || "NOT_STARTED".equals(current.phase()))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场盲注时钟尚未开始，无法判断截止级别");
        Map<String, Object> battle = battle(battleId, false);
        List<Stage> schedule = stages(battle);
        int cutoffIndex = -1;
        for (int i = 0; i < schedule.size(); i++) {
            if (schedule.get(i).level() == cutoffLevel) { cutoffIndex = i; break; }
        }
        if (cutoffIndex < 0 || current.stageIndex() > cutoffIndex)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该现场事件已超过本场盲注截止级别");
    }

    @Transactional
    public State control(Long battleId, String action, String reason) {
        Map<String, Object> battle = battle(battleId, true);
        if (number(battle.get("status")) != 2)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "只有进行中的比赛可操作时钟");
        List<Stage> stages = stages(battle);
        if (stages.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场模板尚未配置盲注级别");
        String command = action == null ? "" : action.toUpperCase();
        if (!List.of("PAUSE", "RESUME", "NEXT", "PREVIOUS", "ADD_MINUTE", "SUBTRACT_MINUTE").contains(command))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的时钟操作");
        if (List.of("NEXT", "PREVIOUS", "ADD_MINUTE", "SUBTRACT_MINUTE").contains(command)
                && (reason == null || reason.isBlank() || reason.length() > 200))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "人工调整须填写 1–200 字原因");
        authorize(battle);
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> row = clockRow(battleId, true);
        if (row == null) {
            jdbc.update("INSERT INTO bt_battle_clock(battle_id,tenant_id,store_id,stage_index,remaining_seconds,running_since,paused) VALUES(?,?,?,?,?,?,0)",
                    battleId, TenantContext.tenantId(), TenantContext.storeId(), 0,
                    stages.get(0).durationSeconds(), Timestamp.valueOf(startedAt(battle)));
            row = clockRow(battleId, true);
        }
        Position before = position(row, stages, startedAt(battle), now);
        if (before.stageIndex() >= stages.size() && !"PREVIOUS".equals(command))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "盲注表已经走完，可人工退回上一级");
        int index = before.stageIndex(), remaining = before.remainingSeconds();
        boolean paused = before.paused();
        switch (command) {
            case "PAUSE" -> paused = true;
            case "RESUME" -> paused = false;
            case "NEXT" -> { index++; remaining = index < stages.size() ? stages.get(index).durationSeconds() : 0; }
            case "PREVIOUS" -> { index = Math.max(0, index - 1); remaining = stages.get(index).durationSeconds(); }
            case "ADD_MINUTE" -> remaining = Math.min(86400, remaining + 60);
            case "SUBTRACT_MINUTE" -> {
                remaining -= 60;
                while (remaining <= 0 && index < stages.size() - 1) {
                    index++;
                    remaining += stages.get(index).durationSeconds();
                }
                if (remaining <= 0) { index = stages.size(); remaining = 0; }
            }
            default -> throw new IllegalStateException(command);
        }
        if (index >= stages.size()) paused = true;
        jdbc.update("UPDATE bt_battle_clock SET stage_index=?,remaining_seconds=?,running_since=?,paused=?,version=version+1 " +
                        "WHERE battle_id=? AND tenant_id=? AND store_id=?",
                index, remaining, paused ? null : Timestamp.valueOf(now), paused ? 1 : 0,
                battleId, TenantContext.tenantId(), TenantContext.storeId());
        State after = response(battleId, stages, new Position(index, remaining * 1000L, paused), false, revision(row) + 1);
        audit.record("BATTLE_CLOCK_" + command, "BATTLE", battleId, 1,
                Map.of("beforeStage", before.stageIndex(), "beforeSeconds", before.remainingSeconds(),
                        "afterStage", index, "afterSeconds", remaining, "reason", reason == null ? "" : reason));
        return after;
    }

    private State response(Long battleId, List<Stage> stages, Position p, boolean ended, long revision) {
        if (p.stageIndex() >= stages.size()) return new State(battleId, "FINISHED", p.stageIndex(), 0, null, null, stages.size(), 0, revision);
        Stage next = p.stageIndex() + 1 < stages.size() ? stages.get(p.stageIndex() + 1) : null;
        return new State(battleId, ended || p.paused() ? "PAUSED" : "RUNNING", p.stageIndex(),
                p.remainingSeconds(), stages.get(p.stageIndex()), next, stages.size(), p.remainingMs(), revision);
    }

    private Position position(Map<String, Object> row, List<Stage> stages, LocalDateTime started, LocalDateTime now) {
        int index = row == null ? 0 : number(row.get("stage_index"));
        long remaining = 1000L * (row == null ? stages.get(0).durationSeconds() : number(row.get("remaining_seconds")));
        Object pausedValue = row == null ? null : row.get("paused");
        boolean paused = Boolean.TRUE.equals(pausedValue) || number(pausedValue) != 0;
        if (paused || index >= stages.size()) return new Position(index, remaining, paused);
        LocalDateTime anchor = row == null ? started : time(row.get("running_since"));
        long elapsed = Math.max(0, Duration.between(anchor, now).toMillis());
        while (index < stages.size() && elapsed >= remaining) {
            elapsed -= remaining;
            index++;
            remaining = index < stages.size() ? stages.get(index).durationSeconds() * 1000L : 0;
        }
        return new Position(index, index < stages.size() ? remaining - elapsed : 0, false);
    }

    private void authorize(Map<String, Object> battle) {
        List<MembershipView> roles = memberships.listByUser(TenantContext.tenantId(), TenantContext.userId());
        boolean manager = roles.stream().anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId())
                && List.of("MANAGER", "OWNER").contains(r.roleKey));
        if (manager) {
            if (number(battle.get("tableCount")) > 1
                    && !Objects.equals(((Number) battle.get("createdBy")).longValue(), TenantContext.userId()))
                throw new BusinessException(ErrorCode.FORBIDDEN, "仅创建本场比赛的总控店长可控制时钟");
            return;
        }
        boolean dealer = roles.stream().anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId()) && "DEALER".equals(r.roleKey));
        if (!dealer || number(battle.get("tableCount")) > 1)
            throw new BusinessException(ErrorCode.FORBIDDEN, "该比赛时钟只能由店长控制");
        Integer assigned = jdbc.queryForObject("SELECT COUNT(1) FROM bt_dealer_table_assignment " +
                        "WHERE tenant_id=? AND store_id=? AND battle_id=? AND table_id=? AND dealer_id=? AND ended_at IS NULL",
                Integer.class, TenantContext.tenantId(), TenantContext.storeId(), battle.get("id"), battle.get("tableId"), TenantContext.userId());
        if (assigned == null || assigned == 0) throw new BusinessException(ErrorCode.FORBIDDEN, "仅本桌当前主荷官可控制时钟");
    }

    private Map<String, Object> battle(Long id, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT b.id,b.status,b.created_by AS createdBy,b.snapshot_json AS snapshotJson,b.start_time AS startTime," +
                        "b.end_time AS endTime,t.battle_type AS battleType," +
                        "(SELECT COUNT(1) FROM bt_battle_table x WHERE x.battle_id=b.id AND x.deleted_at IS NULL) AS tableCount," +
                        "(SELECT x.id FROM bt_battle_table x WHERE x.battle_id=b.id AND x.deleted_at IS NULL LIMIT 1) AS tableId " +
                        "FROM bt_battle b JOIN bt_template t ON t.id=b.template_id WHERE b.id=? AND b.tenant_id=? AND b.store_id=? " +
                        "AND b.deleted_at IS NULL" + (lock ? " FOR UPDATE" : ""), id, TenantContext.tenantId(), TenantContext.storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        Map<String, Object> battle = rows.get(0);
        return battle;
    }

    private Map<String, Object> clockRow(Long battleId, boolean lock) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM bt_battle_clock WHERE battle_id=? AND tenant_id=? AND store_id=?" +
                        (lock ? " FOR UPDATE" : ""), battleId, TenantContext.tenantId(), TenantContext.storeId());
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<Stage> stages(Map<String, Object> battle) {
        try {
            JsonNode blind = json.readTree(String.valueOf(battle.get("snapshotJson"))).path("config").path("blind");
            List<Stage> stages = new ArrayList<>();
            int level = 0;
            if (blind.isArray()) for (JsonNode row : blind) {
                boolean rest = "BREAK".equalsIgnoreCase(row.path("kind").asText());
                int duration = row.path("dur").asInt(0);
                if (duration < 1 || duration > 240) throw new IllegalArgumentException("invalid duration");
                stages.add(new Stage(rest ? "BREAK" : "BLIND", rest ? 0 : ++level, duration * 60,
                        rest ? 0 : row.path("sb").asLong(), rest ? 0 : row.path("bb").asLong(),
                        rest ? 0 : row.path("ante").asLong()));
            }
            return stages;
        } catch (Exception e) { throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛盲注快照无效"); }
    }

    private LocalDateTime startedAt(Map<String, Object> battle) {
        LocalDateTime start = time(battle.get("startTime"));
        if (start == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛缺少实际开赛时间");
        return start;
    }

    private LocalDateTime effectiveNow(Map<String, Object> battle) {
        LocalDateTime end = time(battle.get("endTime"));
        return number(battle.get("status")) >= 3 && end != null ? end : LocalDateTime.now();
    }

    private static long revision(Map<String, Object> row) {
        return row != null && row.get("version") instanceof Number version ? version.longValue() : 0;
    }

    private static int number(Object value) { return value instanceof Number n ? n.intValue() : 0; }
    private static LocalDateTime time(Object value) {
        if (value instanceof Timestamp stamp) return stamp.toLocalDateTime();
        if (value instanceof LocalDateTime local) return local;
        return null;
    }
}
