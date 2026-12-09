package com.somtop.modules.item.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.item.domain.SkuEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SkuMapper extends BaseMapper<SkuEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_sku WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND item_id=#{itemId} AND deleted_at IS NULL ORDER BY id")
    List<SkuEntity> listByItem(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("itemId") Long itemId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_sku WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND item_id=#{itemId} AND deleted_at IS NULL")
    SkuEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("itemId") Long itemId);

    @InterceptorIgnore(tenantLine = "true")
    @Delete("DELETE FROM it_sku WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND item_id=#{itemId}")
    int deleteByItem(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("itemId") Long itemId);
}
