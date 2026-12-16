package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattlePlayerEntity;
import com.somtop.modules.battle.domain.BattlePlayerView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface BattlePlayerMapper extends BaseMapper<BattlePlayerEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND player_id=#{playerId} AND deleted_at IS NULL FOR UPDATE")
    BattlePlayerEntity lock(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                            @Param("battleId") Long battleId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND player_id=#{playerId} AND deleted_at IS NULL")
    BattlePlayerEntity find(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                            @Param("battleId") Long battleId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT p.* FROM bt_battle_player p JOIN bt_battle b ON b.id=p.battle_id " +
            "AND b.tenant_id=p.tenant_id AND b.store_id=p.store_id " +
            "WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.player_id=#{playerId} " +
            "AND p.table_id IS NOT NULL AND p.status IN (1,5) AND p.deleted_at IS NULL " +
            "AND b.status IN (0,1,2) AND b.deleted_at IS NULL FOR UPDATE")
    List<BattlePlayerEntity> lockActiveSeatedByPlayer(@Param("tenantId") Long tenantId,
            @Param("storeId") Long storeId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE bt_battle_player SET table_id=NULL,seat_no=NULL,status=4,ticket_status='MOVED'," +
            "updated_at=NOW(3),version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId} " +
            "AND store_id=#{storeId} AND status=5 AND deleted_at IS NULL")
    int releasePendingSeatForMove(@Param("id") Long id, @Param("tenantId") Long tenantId,
            @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT p.id,p.player_id AS playerId,pl.sid,pl.name,pl.phone,pl.avatar_url AS avatarUrl,p.table_id AS tableId,p.seat_no AS seatNo,p.status,p.chips,p.rebuy_count AS rebuyCount,p.add_on_count AS addOnCount,p.rank_no AS rankNo,p.score,p.ticket_status AS ticketStatus,p.joined_at AS joinedAt,p.seated_at AS seatedAt " +
            "FROM bt_battle_player p JOIN as_player pl ON pl.id=p.player_id " +
            "WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.battle_id=#{battleId} AND p.deleted_at IS NULL ORDER BY p.id")
    List<BattlePlayerView> listByBattle(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND deleted_at IS NULL")
    int countByBattle(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND status IN (0,1,5) AND deleted_at IS NULL")
    int countActiveByBattle(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND table_id=#{tableId} AND seat_no=#{seatNo} AND deleted_at IS NULL AND status IN (0,1,5) FOR UPDATE")
    List<Long> lockOccupiedSeat(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId,
                     @Param("tableId") Long tableId, @Param("seatNo") Integer seatNo);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND status=1 AND deleted_at IS NULL")
    int countSeated(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM bt_battle_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND status=5 AND deleted_at IS NULL")
    int countPendingCard(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT p.id,p.player_id AS playerId,pl.sid,pl.name,pl.phone,pl.avatar_url AS avatarUrl,p.table_id AS tableId,p.seat_no AS seatNo,p.status,p.chips,p.rebuy_count AS rebuyCount,p.add_on_count AS addOnCount,p.rank_no AS rankNo,p.score,p.ticket_status AS ticketStatus,p.joined_at AS joinedAt,p.seated_at AS seatedAt " +
            "FROM bt_battle_player p JOIN as_player pl ON pl.id=p.player_id " +
            "WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.battle_id=#{battleId} AND p.status=5 AND p.deleted_at IS NULL ORDER BY p.id FOR UPDATE")
    List<BattlePlayerView> lockPendingPlayers(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE bt_battle_player SET table_id=NULL, seat_no=NULL, status=#{status}, updated_at=NOW(3), version=version+1 " +
            "WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND battle_id=#{battleId} AND player_id=#{playerId}")
    int clearSeat(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("battleId") Long battleId,
                  @Param("playerId") Long playerId, @Param("status") Integer status);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE bt_battle_player SET table_id=NULL,seat_no=NULL,status=4,ticket_status='DEALER_CANCELLED'," +
            "updated_at=NOW(3),version=version+1 WHERE tenant_id=#{tenantId} AND store_id=#{storeId} " +
            "AND battle_id=#{battleId} AND player_id=#{playerId} AND status=5 AND deleted_at IS NULL")
    int cancelPendingSeatByDealer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                  @Param("battleId") Long battleId, @Param("playerId") Long playerId);
}
