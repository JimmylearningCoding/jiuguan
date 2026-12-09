package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BoothEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface BoothMapper extends BaseMapper<BoothEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.*,b.created_at AS createTime,u.nickname AS createAdminName FROM bt_booth b LEFT JOIN id_user u ON u.id=b.created_by WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL ORDER BY b.sort,b.booth_no,b.id")
    List<BoothEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_booth WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    BoothEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(MAX(booth_no),0) FROM bt_booth WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    Integer maxBoothNo(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
