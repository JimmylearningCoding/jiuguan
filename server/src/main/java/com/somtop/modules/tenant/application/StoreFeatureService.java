package com.somtop.modules.tenant.application;

import com.somtop.common.context.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StoreFeatureService {
    private final JdbcTemplate jdbc;
    public StoreFeatureService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public boolean isEnabled(String featureKey) {
        return isEnabled(TenantContext.tenantId(), TenantContext.storeId(), featureKey);
    }

    public boolean isEnabled(Long tenantId, Long storeId, String featureKey) {
        if (tenantId == null || storeId == null || featureKey == null) return false;
        Integer found = jdbc.queryForObject("SELECT COUNT(1) FROM tn_store_feature WHERE tenant_id=? AND store_id=? AND feature_key=? AND enabled=1 AND deleted_at IS NULL",
                Integer.class, tenantId, storeId, featureKey);
        return found != null && found > 0;
    }
}
