package com.somtop.modules.platform.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.modules.identity.api.dto.AuthDtos.ImpersonateResponse;
import com.somtop.modules.identity.api.dto.AuthDtos.StoreVO;
import com.somtop.modules.platform.domain.PlatformAuditEntity;
import com.somtop.modules.platform.infrastructure.PlatformAuditMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PlatformService {
    private final TenantMapper tenantMapper;
    private final StoreMapper storeMapper;
    private final JwtService jwtService;
    private final PlatformAuditMapper auditMapper;
    private final PlatformAuditService auditService;

    public PlatformService(TenantMapper tenantMapper, StoreMapper storeMapper, JwtService jwtService,
                           PlatformAuditMapper auditMapper, PlatformAuditService auditService) {
        this.tenantMapper = tenantMapper;
        this.storeMapper = storeMapper;
        this.jwtService = jwtService;
        this.auditMapper = auditMapper;
        this.auditService = auditService;
    }

    public List<Map<String, Object>> tenants() {
        return tenantMapper.selectList(null).stream()
                .map(t -> Map.<String, Object>of("id", t.id, "code", t.code, "name", t.name, "status", t.status,
                        "expireAt", t.expireAt == null ? "" : t.expireAt.toString()))
                .toList();
    }

    public List<StoreVO> stores(Long tenantId) {
        List<StoreEntity> stores = tenantId == null ? storeMapper.listAll() : storeMapper.listByTenant(tenantId);
        return stores.stream().map(s -> new StoreVO(s.id, s.name, s.address, s.status)).toList();
    }

    public ImpersonateResponse impersonate(Long storeId, String reason, Long platformUserId) {
        StoreEntity store = storeMapper.findByIdIgnoreTenant(storeId);
        if (store == null) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在");
        if (reason == null || reason.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "必须填写进店原因");
        String token = jwtService.issue(platformUserId.toString(), store.tenantId, store.id, "admin",
                Set.of("*:*:*"), platformUserId, 900);
        auditService.record(platformUserId, "IMPERSONATE", "STORE", storeId,
                Map.of("reason", reason, "tenantId", store.tenantId, "storeName", store.name));
        return new ImpersonateResponse(token, 900, new StoreVO(store.id, store.name, store.address, store.status));
    }

    public List<PlatformAuditEntity> recentAudit() { return auditMapper.recent(100); }
}
