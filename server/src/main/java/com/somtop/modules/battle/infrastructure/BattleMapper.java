package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattleView;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface BattleMapper extends BaseMapper<BattleEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.* FROM bt_battle b WHERE b.id=#{id} AND b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL FOR UPDATE")
    BattleEntity lock(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.*,t.name AS templateName,t.battle_type AS templateType,t.code AS templateCode,u.nickname AS createdByName," +
            "(SELECT GROUP_CONCAT(t2.table_name SEPARATOR '、') FROM bt_battle_table t2 WHERE t2.battle_id=b.id AND t2.deleted_at IS NULL) AS tableNames," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL AND p.status IN (0,5)) AS pendingCount," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL AND p.status=1) AS confirmedCount " +
            "FROM bt_battle b LEFT JOIN bt_template t ON t.id=b.template_id LEFT JOIN id_user u ON u.id=b.created_by " +
            "WHERE b.id=#{id} AND b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL")
    BattleEntity findOne(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.id,b.name,b.status,b.template_id AS templateId,t.name AS templateName,t.battle_type AS battleType,t.code AS templateCode," +
            "b.template_version AS templateVersion,b.room_name AS roomName,b.open_time AS openTime,b.start_time AS startTime,b.expected_start_at AS expectedStartAt," +
            "b.created_at AS createdAt,b.settled_at AS settledAt,b.end_time AS endTime,b.remark," +
            "u.nickname AS createdByName," +
            "(SELECT GROUP_CONCAT(t2.table_name SEPARATOR '、') FROM bt_battle_table t2 WHERE t2.battle_id=b.id AND t2.deleted_at IS NULL) AS tableNames," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL) AS playerCount," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL AND p.status IN (0,5)) AS pendingCount," +
            "(SELECT COUNT(1) FROM bt_battle_player p WHERE p.battle_id=b.id AND p.deleted_at IS NULL AND p.status=1) AS confirmedCount," +
            "(SELECT COUNT(1) FROM bt_battle_table t2 WHERE t2.battle_id=b.id AND t2.deleted_at IS NULL) AS tableCount " +
            "FROM bt_battle b LEFT JOIN bt_template t ON t.id=b.template_id LEFT JOIN id_user u ON u.id=b.created_by " +
            "WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR b.status=#{status}) " +
            "AND (#{battleId} IS NULL OR b.id=#{battleId}) " +
            "AND (#{templateId} IS NULL OR b.template_id=#{templateId}) " +
            "AND (#{roomId} IS NULL OR EXISTS (SELECT 1 FROM bt_battle_table bt WHERE bt.battle_id=b.id AND bt.tenant_id=b.tenant_id AND bt.store_id=b.store_id AND bt.room_id=#{roomId} AND bt.deleted_at IS NULL)) " +
            "AND (#{createdFrom} IS NULL OR b.created_at>=#{createdFrom}) " +
            "AND (#{createdTo} IS NULL OR b.created_at<#{createdTo}) " +
            "AND (#{playerSid} IS NULL OR EXISTS (SELECT 1 FROM bt_battle_player bp JOIN as_player ap ON ap.id=bp.player_id WHERE bp.battle_id=b.id AND bp.deleted_at IS NULL AND ap.sid=#{playerSid})) " +
            "ORDER BY b.id DESC LIMIT #{offset},#{limit}")
    List<BattleView> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                          @Param("status") Integer status, @Param("battleId") Long battleId,
                          @Param("templateId") Long templateId, @Param("roomId") Long roomId, @Param("playerSid") String playerSid,
                          @Param("createdFrom") LocalDateTime createdFrom, @Param("createdTo") LocalDateTime createdTo,
                          @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle b WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR b.status=#{status}) AND (#{battleId} IS NULL OR b.id=#{battleId}) " +
            "AND (#{templateId} IS NULL OR b.template_id=#{templateId}) " +
            "AND (#{roomId} IS NULL OR EXISTS (SELECT 1 FROM bt_battle_table bt WHERE bt.battle_id=b.id AND bt.tenant_id=b.tenant_id AND bt.store_id=b.store_id AND bt.room_id=#{roomId} AND bt.deleted_at IS NULL)) " +
            "AND (#{createdFrom} IS NULL OR b.created_at>=#{createdFrom}) AND (#{createdTo} IS NULL OR b.created_at<#{createdTo}) " +
            "AND (#{playerSid} IS NULL OR EXISTS (SELECT 1 FROM bt_battle_player bp JOIN as_player ap ON ap.id=bp.player_id WHERE bp.battle_id=b.id AND bp.deleted_at IS NULL AND ap.sid=#{playerSid}))")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("status") Integer status,
               @Param("battleId") Long battleId, @Param("templateId") Long templateId, @Param("roomId") Long roomId, @Param("playerSid") String playerSid,
               @Param("createdFrom") LocalDateTime createdFrom, @Param("createdTo") LocalDateTime createdTo);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_table t JOIN bt_battle b ON b.id=t.battle_id " +
            "WHERE t.tenant_id=#{tenantId} AND t.store_id=#{storeId} AND t.room_id=#{roomId} AND t.deleted_at IS NULL AND t.closed_at IS NULL " +
            "AND b.deleted_at IS NULL AND b.status IN (0,1,2)")
    int countActiveByRoom(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("roomId") Long roomId);
}
