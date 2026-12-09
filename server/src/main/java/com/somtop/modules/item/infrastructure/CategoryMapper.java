package com.somtop.modules.item.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.item.domain.CategoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CategoryMapper extends BaseMapper<CategoryEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM it_category WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY sort,id")
    List<CategoryEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
