package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.BonusBatchEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface BonusBatchMapper extends BaseMapper<BonusBatchEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_bonus_batch WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND remaining_cent>0 AND deleted_at IS NULL " +
            "AND (expire_at IS NULL OR expire_at > NOW(3)) ORDER BY expire_at IS NULL, expire_at, id")
    List<BonusBatchEntity> listUsable(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE as_bonus_batch SET remaining_cent=remaining_cent-#{amount}, updated_at=NOW(3), version=version+1 WHERE id=#{id} AND remaining_cent>=#{amount}")
    int consume(@Param("id") Long id, @Param("amount") Long amount);
}
