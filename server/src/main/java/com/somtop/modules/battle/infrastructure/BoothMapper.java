package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BoothEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BoothMapper extends BaseMapper<BoothEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_booth WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL AND status=1 ORDER BY sort,id")
    List<BoothEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
