package com.somtop.modules.finance.application;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.time.LocalDate;
import java.util.*;

@Service
public class FinanceService {
    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public FinanceService(JdbcTemplate jdbc, AuditService auditService, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> reconciliation(String date) {
        LocalDate d = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date);
        long gross = amount("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND status IN (1,3) AND deleted_at IS NULL AND DATE(paid_at)=?", d);
        long refund = amount("SELECT COALESCE(SUM(amount_cent),0) FROM pm_refund WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL AND DATE(refunded_at)=?", d);
        long paymentCount = amount("SELECT COUNT(1) FROM pm_payment WHERE tenant_id=? AND store_id=? AND status IN (1,3) AND deleted_at IS NULL AND DATE(paid_at)=?", d);
        long refundCount = amount("SELECT COUNT(1) FROM pm_refund WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL AND DATE(refunded_at)=?", d);
        long orderCount = amount("SELECT COUNT(1) FROM od_order WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL AND DATE(created_at)=?", d);
        List<Map<String, Object>> methods = jdbc.queryForList("SELECT method,COUNT(1) AS count,COALESCE(SUM(amount_cent),0) AS amountCent FROM pm_payment WHERE tenant_id=? AND store_id=? AND status IN (1,3) AND deleted_at IS NULL AND DATE(paid_at)=? GROUP BY method ORDER BY method", TenantContext.tenantId(), TenantContext.storeId(), d);
        List<Map<String, Object>> refunds = jdbc.queryForList("SELECT method,COUNT(1) AS count,COALESCE(SUM(amount_cent),0) AS amountCent FROM pm_refund WHERE tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL AND DATE(refunded_at)=? GROUP BY method ORDER BY method", TenantContext.tenantId(), TenantContext.storeId(), d);
        List<Map<String, Object>> closed = jdbc.queryForList("SELECT id,status,closed_by AS closedBy,closed_at AS closedAt,remark FROM fn_daily_close WHERE tenant_id=? AND store_id=? AND biz_date=? AND deleted_at IS NULL", TenantContext.tenantId(), TenantContext.storeId(), d);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", d.toString());
        result.put("grossCent", gross);
        result.put("refundCent", refund);
        result.put("netCent", gross - refund);
        result.put("paymentCount", paymentCount);
        result.put("refundCount", refundCount);
        result.put("orderCount", orderCount);
        result.put("methods", methods);
        result.put("refundMethods", refunds);
        result.put("closed", !closed.isEmpty());
        if (!closed.isEmpty()) result.put("close", closed.get(0));
        return result;
    }

    @Transactional
    public Map<String, Object> close(String date, String remark) {
        LocalDate d = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date);
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM fn_daily_close WHERE tenant_id=? AND store_id=? AND biz_date=? AND deleted_at IS NULL", TenantContext.tenantId(), TenantContext.storeId(), d);
        if (!existing.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该营业日已结账");
        Map<String, Object> r = reconciliation(d.toString());
        String methods = json(r.get("methods"));
        long id = insert("INSERT INTO fn_daily_close(tenant_id,store_id,biz_date,gross_cent,refund_cent,net_cent,order_count,payment_count,refund_count,methods_json,status,closed_by,remark) VALUES(?,?,?,?,?,?,?,?,?,?,1,?,?)",
                TenantContext.tenantId(), TenantContext.storeId(), d, r.get("grossCent"), r.get("refundCent"), r.get("netCent"),
                r.get("orderCount"), r.get("paymentCount"), r.get("refundCount"), methods, TenantContext.userId(), remark);
        auditService.record("FINANCE_CLOSE", "DAILY_CLOSE", id, 1, Map.of("date", d.toString(), "netCent", r.get("netCent")));
        return Map.of("id", id, "date", d.toString(), "grossCent", r.get("grossCent"), "refundCent", r.get("refundCent"),
                "netCent", r.get("netCent"), "status", 1);
    }

    public String paymentsCsv(String date) {
        LocalDate d = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT p.id,p.biz_id AS bizId,pl.sid,pl.name,p.method,p.amount_cent AS amountCent,p.status,p.paid_at AS paidAt,p.remark " +
                "FROM pm_payment p LEFT JOIN as_player pl ON pl.id=p.player_id WHERE p.tenant_id=? AND p.store_id=? AND p.deleted_at IS NULL AND DATE(p.paid_at)=? ORDER BY p.id", TenantContext.tenantId(), TenantContext.storeId(), d);
        StringBuilder b = new StringBuilder("paymentId,orderId,playerSid,playerName,method,amountCent,status,paidAt,remark\n");
        for (Map<String, Object> r : rows) {
            b.append(csv(r.get("id"))).append(',').append(csv(r.get("bizId"))).append(',').append(csv(r.get("sid"))).append(',')
                    .append(csv(r.get("name"))).append(',').append(csv(r.get("method"))).append(',').append(csv(r.get("amountCent"))).append(',')
                    .append(csv(r.get("status"))).append(',').append(csv(r.get("paidAt"))).append(',').append(csv(r.get("remark"))).append('\n');
        }
        return b.toString();
    }

    private String csv(Object value) {
        if (value == null) return "";
        String s = String.valueOf(value).replace("\"", "\"\"");
        return s.contains(",") || s.contains("\n") || s.contains("\"") ? "\"" + s + "\"" : s;
    }

    public Map<String, Object> closes(int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,biz_date AS bizDate,gross_cent AS grossCent,refund_cent AS refundCent,net_cent AS netCent,order_count AS orderCount,payment_count AS paymentCount,refund_count AS refundCount,status,closed_by AS closedBy,closed_at AS closedAt,remark FROM fn_daily_close WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY biz_date DESC LIMIT ? OFFSET ?",
                TenantContext.tenantId(), TenantContext.storeId(), size, (p - 1) * size);
        long total = amount("SELECT COUNT(1) FROM fn_daily_close WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL", null);
        return Map.of("rows", rows, "total", total, "page", p, "pageSize", size);
    }

    private long amount(String sql, LocalDate date) {
        Long n = date == null
                ? jdbc.queryForObject(sql, Long.class, TenantContext.tenantId(), TenantContext.storeId())
                : jdbc.queryForObject(sql, Long.class, TenantContext.tenantId(), TenantContext.storeId(), date);
        return n == null ? 0 : n;
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value); } catch (Exception e) { return "[]"; }
    }

    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }
}
