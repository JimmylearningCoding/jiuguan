package com.somtop.modules.player.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.stereotype.Service;

@Service
public class CustomerAssetService {
    private final PlayerMapper playerMapper;
    private final AssetService assetService;

    public CustomerAssetService(PlayerMapper playerMapper, AssetService assetService) {
        this.playerMapper = playerMapper;
        this.assetService = assetService;
    }

    public AssetSummary mine() {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        return assetService.summary(player.sid);
    }
}
