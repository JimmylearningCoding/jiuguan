package com.somtop.modules.item.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.item.domain.ItemEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ItemMapper extends BaseMapper<ItemEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_item WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY is_core DESC,id")
    List<ItemEntity> listAll(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_item WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND sell_status=1 AND deleted_at IS NULL ORDER BY is_core DESC,id")
    List<ItemEntity> listSelling(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_item WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    ItemEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_item WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL FOR UPDATE")
    ItemEntity lockOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
