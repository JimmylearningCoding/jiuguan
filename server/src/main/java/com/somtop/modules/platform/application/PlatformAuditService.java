package com.somtop.modules.platform.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.web.RequestUtils;
import com.somtop.modules.platform.domain.PlatformAuditEntity;
import com.somtop.modules.platform.infrastructure.PlatformAuditMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

@Service
public class PlatformAuditService {
    private final PlatformAuditMapper mapper;
    private final ObjectMapper objectMapper;

    public PlatformAuditService(PlatformAuditMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    public void record(Long operatorId, String action, String targetType, Long targetId, Map<String, ?> payload) {
        PlatformAuditEntity e = new PlatformAuditEntity();
        e.operatorId = operatorId;
        e.action = action;
        e.targetType = targetType;
        e.targetId = targetId;
        e.result = "SUCCESS";
        e.payloadJson = toJson(payload);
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

    private String toJson(Map<String, ?> payload) {
        if (payload == null) return "{}";
        try { return objectMapper.writeValueAsString(payload); } catch (Exception e) { return "{}"; }
    }
}
