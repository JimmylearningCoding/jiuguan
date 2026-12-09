package com.somtop.modules.worklog.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class DealerWorkLogService {
    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    public DealerWorkLogService(JdbcTemplate jdbc, AuditService auditService) { this.jdbc = jdbc; this.auditService = auditService; }

    public Map<String, Object> list(Integer page, Integer pageSize, Long battleId, String battleType, Integer status, Long gmId, String start, String end) {
        int p = Math.max(1, page == null ? 1 : page), size = Math.min(100, Math.max(1, pageSize == null ? 20 : pageSize));
        StringBuilder where = new StringBuilder(" WHERE w.tenant_id=? AND w.store_id=? AND w.deleted_at IS NULL ");
        List<Object> args = new ArrayList<>(List.of(tid(), sid()));
        if (battleId != null) { where.append(" AND w.battle_id=? "); args.add(battleId); }
        if (battleType != null && !battleType.isBlank()) { where.append(" AND t.battle_type=? "); args.add(battleType); }
        if (gmId != null) { where.append(" AND w.dealer_id=? "); args.add(gmId); }
        if (start != null && !start.isBlank()) { where.append(" AND w.created_at>=? "); args.add(start + " 00:00:00"); }
        if (end != null && !end.isBlank()) { where.append(" AND w.created_at<=? "); args.add(end + " 23:59:59"); }
        if (status != null) { where.append(" AND CASE WHEN b.status=3 THEN 1 WHEN b.status=4 THEN 2 ELSE 0 END=? "); args.add(status); }
        String from = " FROM bt_work_log w JOIN bt_battle b ON b.id=w.battle_id LEFT JOIN id_user u ON u.id=w.dealer_id LEFT JOIN bt_template t ON t.id=b.template_id" + where;
        Long total = jdbc.queryForObject("SELECT COUNT(1)" + from, Long.class, args.toArray());
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT w.id,w.battle_id AS battleId,b.name AS roomName,b.status AS battleStatus,t.battle_type AS battleType," +
                "w.dealer_id AS startGmId,u.nickname AS startGmName,w.dealer_id AS endGmId,u.nickname AS endGmName,w.minutes AS durationMinutes," +
                "CASE WHEN b.status=3 THEN 1 WHEN b.status=4 THEN 2 ELSE 0 END AS status,b.start_time AS startTime,b.end_time AS endTime,w.created_at AS createTime,w.updated_at AS updateTime" +
                from + " ORDER BY w.id DESC LIMIT ?,?", append(args, (p-1)*size, size).toArray());
        Map<String,Object> out = new LinkedHashMap<>(); out.put("rows", rows); out.put("total", total == null ? 0 : total); out.put("page", p); out.put("pageSize", size);
        out.put("administrators", jdbc.queryForList("SELECT id,nickname AS name FROM id_user WHERE tenant_id=? AND status=1 AND deleted_at IS NULL ORDER BY nickname", tid()));
        return out;
    }

    public Map<String,Object> detail(Long battleId) {
        Map<String,Object> battle = jdbc.queryForMap("SELECT b.id,b.name,b.status,b.start_time AS startTime,b.end_time AS endTime,t.battle_type AS battleType FROM bt_battle b LEFT JOIN bt_template t ON t.id=b.template_id WHERE b.id=? AND b.tenant_id=? AND b.store_id=? AND b.deleted_at IS NULL", battleId, tid(), sid());
        LocalDateTime start = toTime(battle.get("startTime")), end = toTime(battle.get("endTime"));
        Integer total = start == null ? null : (int) Math.max(0, Duration.between(start, end == null ? LocalDateTime.now() : end).toMinutes());
        int bs = ((Number) battle.get("status")).intValue();
        boolean canEdit = total != null && total > 0 && (bs == 2 || bs == 3);
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT id,dealer_id AS dealerId,minutes AS durationMinutes,status FROM bt_work_log WHERE tenant_id=? AND store_id=? AND battle_id=? AND deleted_at IS NULL ORDER BY id", tid(), sid(), battleId);
        List<Map<String,Object>> dealers = jdbc.queryForList("SELECT id,nickname AS name FROM id_user WHERE tenant_id=? AND status=1 AND deleted_at IS NULL ORDER BY nickname", tid());
        Map<String,Object> out = new LinkedHashMap<>(); out.put("battleId", battleId); out.put("roomName", battle.get("name")); out.put("battleType", battle.get("battleType")); out.put("totalDurationMinutes", total); out.put("expectedStatus", bs); out.put("canEdit", canEdit); out.put("rows", rows); out.put("dealers", dealers);
        return out;
    }

    @Transactional
    public void save(Long battleId, Map<String,Object> body) {
        Map<String,Object> battle = detail(battleId);
        if (!Boolean.TRUE.equals(battle.get("canEdit"))) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该比赛无法计算总工时，暂不能编辑");
        Object rawRows = body == null ? null : body.get("rows");
        if (!(rawRows instanceof List<?> list) || list.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写裁判员工时");
        int total = ((Number) body.getOrDefault("totalDurationMinutes", battle.get("totalDurationMinutes"))).intValue();
        Set<Long> seen = new HashSet<>(); int sum = 0;
        List<Map<String,Object>> rows = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m)) continue;
            Long dealerId = m.get("dealerId") == null ? null : Long.valueOf(String.valueOf(m.get("dealerId")));
            int minutes = m.get("durationMinutes") == null ? 0 : Integer.parseInt(String.valueOf(m.get("durationMinutes")));
            if (dealerId == null || minutes < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "裁判员和工时不能为空");
            if (!seen.add(dealerId)) throw new BusinessException(ErrorCode.BAD_REQUEST, "同一比赛的裁判员不能重复");
            sum += minutes; Map<String,Object> row = new LinkedHashMap<>(); row.put("dealerId", dealerId); row.put("minutes", minutes); rows.add(row);
        }
        if (sum != total) throw new BusinessException(ErrorCode.BAD_REQUEST, "裁判员工时总和必须等于比赛总时长");
        int status = ((Number) battle.get("expectedStatus")).intValue() == 3 ? 1 : 0;
        jdbc.update("DELETE FROM bt_work_log WHERE tenant_id=? AND store_id=? AND battle_id=?", tid(), sid(), battleId);
        for (Map<String,Object> r : rows) {
            jdbc.update("INSERT INTO bt_work_log(tenant_id,store_id,battle_id,dealer_id,minutes,status,edited_by) VALUES(?,?,?,?,?,?,?)", tid(), sid(), battleId, r.get("dealerId"), r.get("minutes"), status, TenantContext.userId());
        }
        auditService.record("BATTLE_WORKLOG_SAVE", "BATTLE", battleId, 1, Map.of("rows", rows.size(), "total", total));
    }

    private List<Object> append(List<Object> src, Object... extra) { List<Object> out = new ArrayList<>(src); Collections.addAll(out, extra); return out; }
    private LocalDateTime toTime(Object o) { if (o == null) return null; if (o instanceof java.sql.Timestamp t) return t.toLocalDateTime(); if (o instanceof LocalDateTime t) return t; return LocalDateTime.parse(String.valueOf(o).replace(' ', 'T')); }
    private long tid() { return TenantContext.tenantId(); } private long sid() { return TenantContext.storeId(); }
}
