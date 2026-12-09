package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.RoomEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface RoomMapper extends BaseMapper<RoomEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT r.*,r.created_at AS createTime,u.nickname AS createAdminName FROM bt_room r LEFT JOIN id_user u ON u.id=r.created_by WHERE r.tenant_id=#{tenantId} AND r.store_id=#{storeId} AND r.deleted_at IS NULL ORDER BY r.table_no,r.id")
    List<RoomEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_room WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    RoomEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_room WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL FOR UPDATE")
    RoomEntity lockOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(MAX(table_no),0) FROM bt_room WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    Integer maxTableNo(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id WHERE t.tenant_id=#{tenantId} AND t.store_id=#{storeId} AND t.room_id=#{roomId} AND t.deleted_at IS NULL AND b.deleted_at IS NULL AND b.status IN (0,1,2)")
    int countActiveUsage(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("roomId") Long roomId);
}
