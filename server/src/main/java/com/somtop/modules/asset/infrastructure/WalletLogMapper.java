package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.WalletLogEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface WalletLogMapper extends BaseMapper<WalletLogEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_wallet_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL ORDER BY id DESC LIMIT #{offset},#{limit}")
    List<WalletLogEntity> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                               @Param("playerId") Long playerId, @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_wallet_log WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    WalletLogEntity findByIdem(@Param("key") String key);
}
