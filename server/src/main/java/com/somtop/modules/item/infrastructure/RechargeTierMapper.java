package com.somtop.modules.item.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.item.domain.RechargeTierEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RechargeTierMapper extends BaseMapper<RechargeTierEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM mk_recharge_tier WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY sort,id")
    List<RechargeTierEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM mk_recharge_tier WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND enabled=1 AND deleted_at IS NULL ORDER BY sort,id")
    List<RechargeTierEntity> listEnabled(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM mk_recharge_tier WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    RechargeTierEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
