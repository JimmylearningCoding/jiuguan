package com.somtop.modules.tenant.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class TenantBrandingService {
    private final TenantMapper tenantMapper;

    public TenantBrandingService(TenantMapper tenantMapper) { this.tenantMapper = tenantMapper; }

    public String brandName(TenantEntity tenant) {
        if (tenant == null) return "STARRIVER";
        String value = tenant.brandName;
        if (value == null || value.isBlank()) value = tenant.name;
        return value == null || value.isBlank() ? "STARRIVER" : value.trim();
    }

    public String brandName(Long tenantId) {
        TenantEntity tenant = tenantId == null ? null : tenantMapper.findById(tenantId);
        if (tenant == null) throw new BusinessException(ErrorCode.NOT_FOUND, "租户不存在");
        return brandName(tenant);
    }

    public Map<String, Object> branding(String tenantCode) {
        String code = tenantCode == null || tenantCode.isBlank() ? "starriver" : tenantCode.trim();
        TenantEntity tenant = tenantMapper.findByCode(code);
        if (tenant == null && "somtop".equalsIgnoreCase(code)) tenant = tenantMapper.findByCode("starriver");
        if (tenant == null) throw new BusinessException(ErrorCode.NOT_FOUND, "租户不存在");
        return Map.of("tenantCode", tenant.code == null ? "" : tenant.code, "brandName", brandName(tenant));
    }
}
