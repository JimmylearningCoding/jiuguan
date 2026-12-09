package com.somtop.modules.item.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.item.domain.ComponentEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ComponentMapper extends BaseMapper<ComponentEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_component WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND package_item_id=#{packageItemId} AND deleted_at IS NULL ORDER BY id")
    List<ComponentEntity> listByPackage(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("packageItemId") Long packageItemId);

    @InterceptorIgnore(tenantLine = "true")
    @Delete("DELETE FROM it_component WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND package_item_id=#{packageItemId}")
    int deleteByPackage(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("packageItemId") Long packageItemId);
}
