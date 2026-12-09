package com.somtop.modules.audit.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.web.RequestUtils;
import com.somtop.modules.audit.domain.AuditLogEntity;
import com.somtop.modules.audit.infrastructure.AuditLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

@Service
public class AuditService {
    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    public void record(String action, String targetType, Long targetId, int level, Map<String, ?> params) {
        TenantInfo ctx = TenantContext.get();
        if (ctx == null) return;
        record(ctx.tenantId(), ctx.storeId(), ctx.userId(), action, targetType, targetId, level, params, "SUCCESS");
    }

    public void record(Long tenantId, Long storeId, Long userId, String action, String targetType,
                       Long targetId, int level, Map<String, ?> params, String result) {
        AuditLogEntity e = new AuditLogEntity();
        e.tenantId = tenantId;
        e.storeId = storeId == null ? 0L : storeId;
        e.userId = userId;
        e.action = action;
        e.targetType = targetType;
        e.targetId = targetId;
        e.level = level;
        e.result = result;
        e.paramsJson = toJson(params);
        e.ip = currentIp();
        mapper.insert(e);
    }

    private String currentIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            HttpServletRequest request = sra.getRequest();
            return RequestUtils.ip(request);
        }
        return "";
    }

    private String toJson(Map<String, ?> params) {
        if (params == null) return "{}";
        try { return objectMapper.writeValueAsString(params); }
        catch (Exception e) { return "{}"; }
    }
}
