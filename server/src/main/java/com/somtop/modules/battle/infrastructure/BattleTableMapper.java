package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattleTableEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BattleTableMapper extends BaseMapper<BattleTableEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_battle_table WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND deleted_at IS NULL ORDER BY id")
    List<BattleTableEntity> listByBattle(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_battle_table WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND deleted_at IS NULL")
    BattleTableEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_battle_table WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND deleted_at IS NULL FOR UPDATE")
    BattleTableEntity lockOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);
}
