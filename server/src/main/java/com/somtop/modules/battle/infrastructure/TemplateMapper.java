package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattleTemplateEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface TemplateMapper extends BaseMapper<BattleTemplateEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_template WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY id")
    List<BattleTemplateEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_template WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    BattleTemplateEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT MAX(model_id) FROM bt_template WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    Integer maxModelId(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO bt_template_version(tenant_id,store_id,template_id,template_version,snapshot_json) VALUES(#{tenantId},#{storeId},#{templateId},#{version},#{snapshot})")
    int insertVersion(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                      @Param("templateId") Long templateId, @Param("version") Integer version, @Param("snapshot") String snapshot);
}
