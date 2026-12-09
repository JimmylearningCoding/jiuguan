package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.DebtEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DebtMapper extends BaseMapper<DebtEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_debt WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL ORDER BY id DESC")
    List<DebtEntity> listByPlayer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_debt WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL LIMIT 1 FOR UPDATE")
    DebtEntity lock(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
