package com.somtop.modules.tenant.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface StoreMapper extends BaseMapper<StoreEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM tn_store WHERE id=#{id} AND deleted_at IS NULL")
    StoreEntity findByIdIgnoreTenant(@Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT s.* FROM tn_store s JOIN id_membership m ON m.store_id=s.id AND m.tenant_id=s.tenant_id " +
            "WHERE m.tenant_id=#{tenantId} AND m.user_id=#{userId} AND m.status=1 AND s.deleted_at IS NULL " +
            "ORDER BY s.id")
    List<StoreEntity> listForUser(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM tn_store WHERE deleted_at IS NULL ORDER BY id")
    List<StoreEntity> listAll();

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM tn_store WHERE tenant_id=#{tenantId} AND deleted_at IS NULL ORDER BY id")
    List<StoreEntity> listByTenant(@Param("tenantId") Long tenantId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM tn_store WHERE tenant_id=#{tenantId} AND name=#{name} AND deleted_at IS NULL")
    int countByName(@Param("tenantId") Long tenantId, @Param("name") String name);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM tn_store WHERE tenant_id=#{tenantId} AND deleted_at IS NULL AND status<>0")
    int countActiveByTenant(@Param("tenantId") Long tenantId);
}
