package com.somtop.modules.wine.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class WineService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    public WineService(JdbcTemplate jdbc, ObjectMapper objectMapper) { this.jdbc = jdbc; this.objectMapper = objectMapper; }

    public Map<String, Object> home() {
        Object raw = settings().get("homeWinePackages");
        List<Map<String, Object>> positions = new ArrayList<>();
        if (raw instanceof List<?> list) for (Object o : list) if (o instanceof Map<?, ?> m) positions.add(new LinkedHashMap<>((Map<String, Object>) m));
        positions.removeIf(p -> p.get("position") == null);
        positions.sort(Comparator.comparingInt(p -> ((Number) p.get("position")).intValue()));
        return Map.of("positions", positions);
    }

    public Map<String, Object> saveHome(Map<String, Object> body) {
        Object raw = body == null ? null : body.get("positions");
        if (!(raw instanceof List<?> list)) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少首页套餐配置");
        List<Map<String, Object>> positions = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m) || m.get("position") == null) continue;
            int pos = ((Number) m.get("position")).intValue();
            if (pos < 1 || pos > 4) throw new BusinessException(ErrorCode.BAD_REQUEST, "首页最多 4 个位置");
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("position", pos); p.put("itemId", m.get("itemId")); p.put("imageUrl", m.get("imageUrl") == null ? "" : m.get("imageUrl"));
            positions.add(p);
        }
        positions.sort(Comparator.comparingInt(p -> ((Number) p.get("position")).intValue()));
        Map<String, Object> settings = settings();
        settings.put("homeWinePackages", positions);
        try { jdbc.update("UPDATE tn_store SET settings_json=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND deleted_at IS NULL", objectMapper.writeValueAsString(settings), TenantContext.storeId(), TenantContext.tenantId()); }
        catch (Exception e) { throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存首页套餐失败"); }
        return Map.of("positions", positions);
    }

    private Map<String, Object> settings() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT settings_json FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", TenantContext.storeId(), TenantContext.tenantId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在");
        Object raw = rows.get(0).get("settings_json");
        if (raw == null) return new LinkedHashMap<>();
        try { return objectMapper.readValue(String.valueOf(raw), new TypeReference<LinkedHashMap<String, Object>>() {}); }
        catch (Exception e) { return new LinkedHashMap<>(); }
    }
}
