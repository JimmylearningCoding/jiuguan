package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.WorkLogEntity;
import com.somtop.modules.battle.domain.WorkLogView;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.time.LocalDateTime;

@Mapper
public interface WorkLogMapper extends BaseMapper<WorkLogEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_work_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND dealer_id=#{dealerId} AND deleted_at IS NULL LIMIT 1")
    WorkLogEntity find(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                       @Param("battleId") Long battleId, @Param("dealerId") Long dealerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT w.id,w.battle_id AS battleId,b.name AS battleName,b.status AS battleStatus,w.dealer_id AS dealerId," +
            "w.minutes,w.status,w.created_at AS createdAt FROM bt_work_log w JOIN bt_battle b ON b.id=w.battle_id " +
            "WHERE w.tenant_id=#{tenantId} AND w.store_id=#{storeId} AND w.dealer_id=#{dealerId} AND w.deleted_at IS NULL " +
            "ORDER BY w.id DESC LIMIT #{limit}")
    List<WorkLogView> listByDealer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                   @Param("dealerId") Long dealerId, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT w.id,w.battle_id AS battleId,b.name AS battleName,b.status AS battleStatus,w.dealer_id AS dealerId," +
            "w.minutes,w.status,w.created_at AS createdAt FROM bt_work_log w JOIN bt_battle b ON b.id=w.battle_id " +
            "WHERE w.tenant_id=#{tenantId} AND w.store_id=#{storeId} AND w.dealer_id=#{dealerId} AND w.deleted_at IS NULL " +
            "AND w.created_at>=#{from} ORDER BY w.id DESC LIMIT #{limit}")
    List<WorkLogView> listByDealerSince(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                        @Param("dealerId") Long dealerId, @Param("from") LocalDateTime from,
                                        @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT w.id,w.battle_id AS battleId,b.name AS battleName,b.status AS battleStatus,w.dealer_id AS dealerId," +
            "u.nickname AS dealerName,w.minutes,w.status,w.created_at AS createdAt FROM bt_work_log w " +
            "JOIN bt_battle b ON b.id=w.battle_id LEFT JOIN id_user u ON u.id=w.dealer_id " +
            "WHERE w.tenant_id=#{tenantId} AND w.store_id=#{storeId} AND w.deleted_at IS NULL ORDER BY w.id DESC LIMIT #{limit}")
    List<WorkLogView> listAll(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT w.id,w.battle_id AS battleId,b.name AS battleName,b.status AS battleStatus,w.dealer_id AS dealerId," +
            "u.nickname AS dealerName,w.minutes,w.status,w.created_at AS createdAt FROM bt_work_log w " +
            "JOIN bt_battle b ON b.id=w.battle_id LEFT JOIN id_user u ON u.id=w.dealer_id " +
            "WHERE w.tenant_id=#{tenantId} AND w.store_id=#{storeId} AND w.battle_id=#{battleId} AND w.deleted_at IS NULL ORDER BY w.id")
    List<WorkLogView> listByBattle(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_work_log WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    WorkLogEntity findById(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE bt_work_log SET minutes=#{minutes}, status=#{status}, edited_by=#{editedBy}, updated_at=NOW(3), version=version+1 WHERE id=#{id}")
    int updateMinutes(@Param("id") Long id, @Param("minutes") Integer minutes,
                      @Param("status") Integer status, @Param("editedBy") Long editedBy);
}
