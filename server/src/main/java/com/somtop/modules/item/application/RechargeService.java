package com.somtop.modules.item.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.domain.RechargeTierEntity;
import com.somtop.modules.item.infrastructure.RechargeTierMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.player.api.dto.PlayerDtos.RechargeRequest;
import com.somtop.modules.player.api.dto.PlayerDtos.RechargeTierRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class RechargeService {
    private final RechargeTierMapper tierMapper;
    private final AssetService assetService;
    private final AuditService auditService;

    public RechargeService(RechargeTierMapper tierMapper, AssetService assetService, AuditService auditService) {
        this.tierMapper = tierMapper;
        this.assetService = assetService;
        this.auditService = auditService;
    }

    public List<RechargeTierEntity> list() {
        return tierMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId());
    }

    @Transactional
    public RechargeTierEntity create(RechargeTierRequest req) {
        if (req.amountCent() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "充值金额必须大于 0");
        RechargeTierEntity tier = new RechargeTierEntity();
        tier.tenantId = TenantContext.tenantId(); tier.storeId = TenantContext.storeId();
        tier.amountCent = req.amountCent();
        tier.bonusCent = req.bonusCent() == null ? 0 : req.bonusCent();
        tier.bonusDays = req.bonusDays() == null ? 0 : req.bonusDays();
        tier.enabled = req.enabled() == null ? 1 : req.enabled();
        tier.sort = req.sort() == null ? 0 : req.sort();
        tierMapper.insert(tier);
        auditService.record("RECHARGE_TIER_CREATE", "RECHARGE_TIER", tier.id, 1, Map.of("amountCent", tier.amountCent));
        return tier;
    }

    @Transactional
    public void update(Long id, RechargeTierRequest req) {
        RechargeTierEntity tier = tierMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (tier == null) throw new BusinessException(ErrorCode.NOT_FOUND, "档位不存在");
        tier.amountCent = req.amountCent();
        tier.bonusCent = req.bonusCent() == null ? 0 : req.bonusCent();
        tier.bonusDays = req.bonusDays() == null ? 0 : req.bonusDays();
        if (req.enabled() != null) tier.enabled = req.enabled();
        if (req.sort() != null) tier.sort = req.sort();
        tierMapper.updateById(tier);
        auditService.record("RECHARGE_TIER_UPDATE", "RECHARGE_TIER", id, 1, Map.of("amountCent", tier.amountCent));
    }

    public AssetSummary recharge(String idemKey, RechargeRequest req) {
        return assetService.recharge(idemKey, req);
    }
}
