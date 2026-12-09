package com.somtop.modules.audit.application;

import com.somtop.common.context.TenantContext;
import com.somtop.modules.audit.domain.AuditLogEntity;
import com.somtop.modules.audit.infrastructure.AuditLogMapper;
import com.somtop.modules.identity.api.dto.AuthDtos.AuditLogVO;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditQueryService {
    private final AuditLogMapper mapper;
    public AuditQueryService(AuditLogMapper mapper) { this.mapper = mapper; }

    public List<AuditLogVO> page(int page, int pageSize) {
        int p = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        return mapper.page(TenantContext.tenantId(), TenantContext.storeId(), (p - 1) * size, size)
                .stream().map(this::toVO).toList();
    }

    public long count() { return mapper.count(TenantContext.tenantId(), TenantContext.storeId()); }

    private AuditLogVO toVO(AuditLogEntity e) {
        return new AuditLogVO(e.id, e.action, e.targetType, e.targetId, e.level, e.result, e.ip,
                e.createdAt == null ? null : e.createdAt.toString());
    }
}
