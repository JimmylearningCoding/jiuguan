package com.somtop.modules.notice.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class NoticeService {
    private final JdbcTemplate jdbc;
    public NoticeService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList("SELECT id,title,type,image_url AS imageUrl,body1 AS body,sort,enabled,expire_at AS expireAt,external_url AS externalUrl FROM mk_notice WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY sort,id", TenantContext.tenantId(), TenantContext.storeId());
    }

    public Map<String, Object> create(Map<String, Object> body) {
        String title = str(body.get("title"));
        if (title.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "标题不能为空");
        long id = insert("INSERT INTO mk_notice(tenant_id,store_id,title,type,image_url,body1,sort,enabled,expire_at,external_url) VALUES(?,?,?,?,?,?,?,?,?,?)",
                TenantContext.tenantId(), TenantContext.storeId(), title, body.getOrDefault("type", "NORMAL"), body.get("imageUrl"), body.get("body"),
                body.getOrDefault("sort", 0), Boolean.FALSE.equals(body.get("enabled")) ? 0 : 1,
                body.get("expireAt") == null ? null : LocalDateTime.parse(String.valueOf(body.get("expireAt")).replace(' ', 'T')), body.get("externalUrl"));
        return Map.of("id", id);
    }

    public void update(Long id, Map<String, Object> body) {
        int n = jdbc.update("UPDATE mk_notice SET title=?,type=?,image_url=?,body1=?,sort=?,enabled=?,expire_at=?,external_url=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                body.get("title"), body.getOrDefault("type", "NORMAL"), body.get("imageUrl"), body.get("body"),
                body.getOrDefault("sort", 0), Boolean.FALSE.equals(body.get("enabled")) ? 0 : 1,
                body.get("expireAt") == null ? null : LocalDateTime.parse(String.valueOf(body.get("expireAt")).replace(' ', 'T')),
                body.get("externalUrl"), id, TenantContext.tenantId(), TenantContext.storeId());
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "公告不存在");
    }

    public void delete(Long id) {
        jdbc.update("UPDATE mk_notice SET deleted_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=?", id, TenantContext.tenantId(), TenantContext.storeId());
    }

    private String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> { PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS); for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]); return ps; }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }
}
