package com.somtop.modules.notice.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class NoticeService {
    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    public NoticeService(JdbcTemplate jdbc, AuditService auditService) { this.jdbc = jdbc; this.auditService = auditService; }

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,title,type,image_url AS imgUrl,body1 AS content,body2 AS content2,sort,enabled,expire_at AS expireTime,external_url AS url,remark,created_at AS createdAt FROM mk_notice WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY sort,id", TenantContext.tenantId(), TenantContext.storeId());
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>(r);
            boolean activity = "ACTIVITY".equalsIgnoreCase(String.valueOf(r.get("type")));
            m.put("type", activity ? 1 : 0);
            m.put("typeLabel", activity ? "活动角标" : "普通公告");
            int enabled = r.get("enabled") == null ? 1 : ((Number) r.get("enabled")).intValue();
            m.put("status", enabled == 1 ? 0 : 1);
            m.put("statusLabel", enabled == 1 ? "生效" : "停用");
            m.put("body", r.get("content"));
            m.put("imageUrl", r.get("imgUrl"));
            m.put("body2", r.get("content2"));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> create(Map<String, Object> body) {
        String title = posterTitle(body.get("title"));
        long id = insert("INSERT INTO mk_notice(tenant_id,store_id,title,type,image_url,body1,body2,sort,enabled,expire_at,external_url,remark) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                TenantContext.tenantId(), TenantContext.storeId(), title, typeValue(body.get("type")),
                posterImage(body, true), value(body, "content", "body1", "body"), value(body, "content2", "body2"),
                createSort(body), statusEnabled(body), parseTime(body.get("expireTime") == null ? body.get("expireAt") : body.get("expireTime")),
                value(body, "url", "externalUrl"), value(body, "remark"));
        return Map.of("id", id);
    }

    public void update(Long id, Map<String, Object> body) {
        int enabled = statusEnabled(body);
        int n = jdbc.update("UPDATE mk_notice SET title=?,type=?,image_url=?,body1=?,body2=?,sort=?,enabled=?,expire_at=?,external_url=?,remark=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                posterTitle(body.get("title")), typeValue(body.get("type")), posterImage(body, enabled == 1),
                value(body, "content", "body1", "body"), value(body, "content2", "body2"), updateSort(body, id),
                enabled, parseTime(body.get("expireTime") == null ? body.get("expireAt") : body.get("expireTime")),
                value(body, "url", "externalUrl"), value(body, "remark"), id, TenantContext.tenantId(), TenantContext.storeId());
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
    }

    private String posterTitle(Object raw) {
        String title = str(raw).strip();
        if (title.length() > 80) throw new BusinessException(ErrorCode.BAD_REQUEST, "标题最多 80 个字符");
        return title.isEmpty() ? "店内活动海报" : title;
    }

    private String posterImage(Map<String, Object> body, boolean required) {
        String image = str(value(body, "imgUrl", "imageUrl")).strip();
        if (image.isEmpty()) {
            if (required) throw new BusinessException(ErrorCode.BAD_REQUEST, "请添加活动海报");
            return null;
        }
        if (image.length() <= 500) {
            try {
                URI uri = URI.create(image);
                if ((image.startsWith("/") && !image.startsWith("//") && uri.getRawAuthority() == null)
                        || (uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme())))) return image;
            } catch (IllegalArgumentException ignored) {
                // Report an invalid image address using the same message as an unsupported scheme.
            }
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入有效的图片链接或站内图片路径");
    }

    private int createSort(Map<String, Object> body) {
        Object raw = body.get("sort");
        if (raw != null && !String.valueOf(raw).isBlank()) return num(raw, 0);
        Integer max = jdbc.queryForObject("SELECT COALESCE(MAX(sort),0) FROM mk_notice WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL",
                Integer.class, TenantContext.tenantId(), TenantContext.storeId());
        return (max == null ? 0 : max) + 10;
    }

    private int updateSort(Map<String, Object> body, Long id) {
        Object raw = body.get("sort");
        if (raw != null && !String.valueOf(raw).isBlank()) return num(raw, 0);
        List<Integer> sorts = jdbc.queryForList("SELECT sort FROM mk_notice WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                Integer.class, id, TenantContext.tenantId(), TenantContext.storeId());
        if (sorts.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
        Integer current = sorts.get(0);
        return current == null ? 0 : current;
    }

    @Transactional
    public void move(Long id, String direction) {
        String dir = direction == null ? "" : direction.trim().toUpperCase(Locale.ROOT);
        if (!"UP".equals(dir) && !"DOWN".equals(dir)) throw new BusinessException(ErrorCode.BAD_REQUEST, "排序方向必须是 UP 或 DOWN");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id FROM mk_notice WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY sort,id FOR UPDATE",
                TenantContext.tenantId(), TenantContext.storeId());
        int index = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (((Number) rows.get(i).get("id")).longValue() == id) { index = i; break; }
        }
        if (index < 0) throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
        int target = index + ("UP".equals(dir) ? -1 : 1);
        if (target < 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "已经是第一个公告，不能再上移");
        if (target >= rows.size()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "已经是最后一个公告，不能再下移");
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> row : rows) ids.add(((Number) row.get("id")).longValue());
        Collections.swap(ids, index, target);
        for (int i = 0; i < ids.size(); i++) {
            jdbc.update("UPDATE mk_notice SET sort=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                    (i + 1) * 10, ids.get(i), TenantContext.tenantId(), TenantContext.storeId());
        }
        auditService.record("NOTICE_REORDER", "NOTICE", id, 1,
                Map.of("direction", dir, "fromPosition", index + 1, "toPosition", target + 1));
    }

    public void delete(Long id) {
        jdbc.update("UPDATE mk_notice SET deleted_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=?", id, TenantContext.tenantId(), TenantContext.storeId());
    }

    private String typeValue(Object value) {
        if (value == null) return "ACTIVITY";
        if (value instanceof Number n) return n.intValue() == 1 ? "ACTIVITY" : "NORMAL";
        String s = String.valueOf(value).trim();
        if ("1".equals(s) || "活动角标".equals(s) || "ACTIVITY".equalsIgnoreCase(s)) return "ACTIVITY";
        return "NORMAL";
    }

    private int statusEnabled(Map<String, Object> body) {
        Object status = body.get("status");
        if (status != null) {
            if (status instanceof Number n) return n.intValue() == 0 ? 1 : 0;
            String s = String.valueOf(status);
            if ("0".equals(s) || "true".equalsIgnoreCase(s) || "生效".equals(s)) return 1;
            return 0;
        }
        Object enabled = body.get("enabled");
        if (enabled instanceof Boolean b) return b ? 1 : 0;
        if (enabled instanceof Number n) return n.intValue() == 1 ? 1 : 0;
        return 1;
    }

    private Object value(Map<String, Object> body, String... keys) {
        for (String k : keys) if (body.get(k) != null) return body.get(k);
        return null;
    }

    private int num(Object o, int fallback) {
        if (o instanceof Number n) return n.intValue();
        try { return o == null ? fallback : Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return fallback; }
    }

    private LocalDateTime parseTime(Object value) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        String text = String.valueOf(value).trim().replace(' ', 'T');
        try {
            if (text.length() == 16) text += ":00";
            return LocalDateTime.parse(text);
        } catch (Exception e) {
            try { return java.time.OffsetDateTime.parse(text).toLocalDateTime(); }
            catch (Exception ignored) { throw new BusinessException(ErrorCode.BAD_REQUEST, "时间格式不正确，请使用日期时间选择器"); }
        }
    }

    private String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> { PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS); for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]); return ps; }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }
}
