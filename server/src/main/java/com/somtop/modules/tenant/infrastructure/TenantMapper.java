package com.somtop.modules.tenant.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.tenant.domain.TenantEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TenantMapper extends BaseMapper<TenantEntity> {
    @Select("SELECT * FROM tn_tenant WHERE name=#{name} AND deleted_at IS NULL LIMIT 1")
    TenantEntity findByName(@Param("name") String name);

    @Select("SELECT * FROM tn_tenant WHERE code=#{code} AND deleted_at IS NULL LIMIT 1")
    TenantEntity findByCode(@Param("code") String code);

    @Select("SELECT * FROM tn_tenant WHERE id=#{id} AND deleted_at IS NULL")
    TenantEntity findById(@Param("id") Long id);
}
