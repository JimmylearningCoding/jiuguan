package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattleView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface BattleMapper extends BaseMapper<BattleEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.* FROM bt_battle b WHERE b.id=#{id} AND b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL FOR UPDATE")
    BattleEntity lock(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.* FROM bt_battle b WHERE b.id=#{id} AND b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL")
    BattleEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.id,b.name,b.status,t.name AS templateName,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL) AS playerCount," +
            "(SELECT COUNT(1) FROM bt_battle_table t2 WHERE t2.battle_id=b.id AND t2.deleted_at IS NULL) AS tableCount " +
            "FROM bt_battle b LEFT JOIN bt_template t ON t.id=b.template_id " +
            "WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR b.status=#{status}) ORDER BY b.id DESC LIMIT #{offset},#{limit}")
    List<BattleView> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                          @Param("status") Integer status, @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle b WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL AND (#{status} IS NULL OR b.status=#{status})")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("status") Integer status);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id " +
            "WHERE t.tenant_id=#{tenantId} AND t.store_id=#{storeId} AND t.room_id=#{roomId} AND t.deleted_at IS NULL " +
            "AND b.deleted_at IS NULL AND b.status IN (0,1,2)")
    int countActiveByRoom(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("roomId") Long roomId);
}
