package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.ItemLogEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ItemLogMapper extends BaseMapper<ItemLogEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_item_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL ORDER BY id DESC LIMIT #{offset},#{limit}")
    List<ItemLogEntity> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                             @Param("playerId") Long playerId, @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_item_log WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    ItemLogEntity findByIdem(@Param("key") String key);

    /** 玩家当日比赛游戏卡使用量（报名/Rebuy/Add-on），不包含人工调整、过期和退款。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(SUM(CASE WHEN l.change_qty<0 THEN -l.change_qty ELSE 0 END),0) " +
            "FROM as_item_log l JOIN it_item i ON i.id=l.item_id " +
            "WHERE l.tenant_id=#{tenantId} AND l.store_id=#{storeId} AND l.player_id=#{playerId} " +
            "AND l.deleted_at IS NULL AND i.item_type='GAME_CARD' " +
            "AND l.biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON') " +
            "AND l.created_at>=#{startAt} AND l.created_at<#{endAt}")
    Long todayGameCardUsed(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                           @Param("playerId") Long playerId, @Param("startAt") java.time.LocalDateTime startAt,
                           @Param("endAt") java.time.LocalDateTime endAt);
}
