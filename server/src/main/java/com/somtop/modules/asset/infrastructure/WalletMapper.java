package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.WalletEntity;
import org.apache.ibatis.annotations.*;

@Mapper
public interface WalletMapper extends BaseMapper<WalletEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_wallet WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL LIMIT 1 FOR UPDATE")
    WalletEntity findForUpdate(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_wallet WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL LIMIT 1")
    WalletEntity find(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);
}
