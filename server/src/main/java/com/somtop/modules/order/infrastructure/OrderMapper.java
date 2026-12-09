package com.somtop.modules.order.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface OrderMapper extends BaseMapper<OrderEntity> {
    String VIEW_SQL = "SELECT o.id,o.player_id AS playerId,p.sid,p.name AS playerName,o.status,o.total_cent AS totalCent," +
            "o.drink_card_item_id AS drinkCardItemId,o.drink_card_units AS drinkCardUnits," +
            "(SELECT COALESCE(SUM(pay.amount_cent),0) FROM pm_payment pay WHERE pay.tenant_id=o.tenant_id AND pay.store_id=o.store_id AND pay.biz_type='ORDER' AND pay.biz_id=o.id AND pay.status IN (1,3) AND pay.deleted_at IS NULL) AS paidCent," +
            "(SELECT COALESCE(SUM(r.amount_cent),0) FROM pm_refund r WHERE r.tenant_id=o.tenant_id AND r.store_id=o.store_id AND r.order_id=o.id AND r.status=1 AND r.deleted_at IS NULL) AS refundedCent," +
            "o.delivery_type AS deliveryType,o.delivery_position AS deliveryPosition,o.remark," +
            "(SELECT COUNT(1) FROM od_order_item oi WHERE oi.order_id=o.id AND oi.deleted_at IS NULL) AS itemCount,o.created_at AS createdAt,o.completed_at AS completedAt " +
            "FROM od_order o JOIN as_player p ON p.id=o.player_id ";

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR o.status=#{status}) " +
            "AND (#{keyword} IS NULL OR CAST(o.id AS CHAR) LIKE CONCAT('%',#{keyword},'%') OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%')) " +
            "ORDER BY o.id DESC LIMIT #{offset},#{limit}")
    List<OrderView> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                         @Param("status") Integer status, @Param("keyword") String keyword,
                         @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM od_order o JOIN as_player p ON p.id=o.player_id WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR o.status=#{status}) " +
            "AND (#{keyword} IS NULL OR CAST(o.id AS CHAR) LIKE CONCAT('%',#{keyword},'%') OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%'))")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
               @Param("status") Integer status, @Param("keyword") String keyword);

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.id=#{id} AND o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL")
    OrderView view(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM od_order WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL FOR UPDATE")
    OrderEntity lock(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM od_order WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    OrderEntity findByIdem(@Param("key") String key);

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.player_id=#{playerId} AND o.deleted_at IS NULL ORDER BY o.id DESC LIMIT #{offset},#{limit}")
    List<OrderView> pageByPlayer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                 @Param("playerId") Long playerId, @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM od_order WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL")
    long countByPlayer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);
}
