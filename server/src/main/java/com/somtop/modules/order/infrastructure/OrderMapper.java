package com.somtop.modules.order.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderView;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

@Mapper
public interface OrderMapper extends BaseMapper<OrderEntity> {
    String VIEW_SQL = "SELECT o.id,o.player_id AS playerId,p.sid,p.name AS playerName,o.status,o.total_cent AS totalCent," +
            "o.drink_card_item_id AS drinkCardItemId,o.drink_card_units AS drinkCardUnits," +
            "(SELECT COALESCE(SUM(pay.amount_cent),0) FROM pm_payment pay WHERE pay.tenant_id=o.tenant_id AND pay.store_id=o.store_id AND pay.biz_type='ORDER' AND pay.biz_id=o.id AND pay.status IN (1,3) AND pay.deleted_at IS NULL) AS paidCent," +
            "(SELECT COALESCE(SUM(r.amount_cent),0) FROM pm_refund r WHERE r.tenant_id=o.tenant_id AND r.store_id=o.store_id AND r.order_id=o.id AND r.status=1 AND r.deleted_at IS NULL) AS refundedCent," +
            "o.delivery_type AS deliveryType,o.delivery_position AS deliveryPosition,o.delivery_battle_id AS deliveryBattleId,o.delivery_table_id AS deliveryTableId,o.remark," +
            "(SELECT GROUP_CONCAT(CONCAT(COALESCE(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(oi.snapshot_json,'$.name')),'null'),CONCAT('商品 #',oi.item_id))," +
            "CASE WHEN oi.quantity>1 THEN CONCAT(' ×',oi.quantity) ELSE '' END) ORDER BY oi.id SEPARATOR '、') " +
            "FROM od_order_item oi WHERE oi.tenant_id=o.tenant_id AND oi.store_id=o.store_id AND oi.order_id=o.id AND oi.deleted_at IS NULL) AS productSummary," +
            "(SELECT COUNT(1) FROM od_order_item oi WHERE oi.order_id=o.id AND oi.deleted_at IS NULL) AS itemCount,o.created_at AS createdAt,o.completed_at AS completedAt," +
            "o.handler_id AS handlerId,hu.nickname AS handlerName,hu.username AS handlerUsername " +
            "FROM od_order o JOIN as_player p ON p.id=o.player_id LEFT JOIN id_user hu ON hu.id=o.handler_id AND hu.tenant_id=o.tenant_id ";

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR o.status=#{status}) " +
            "AND (#{keyword} IS NULL OR CAST(o.id AS CHAR) LIKE CONCAT('%',#{keyword},'%') OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%')) " +
            "ORDER BY o.id DESC LIMIT #{offset},#{limit}")
    List<OrderView> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                         @Param("status") Integer status, @Param("keyword") String keyword,
                         @Param("offset") int offset, @Param("limit") int limit);

    String DEALER_SCOPE = "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL " +
            "AND o.delivery_type='DRINK_CARD' AND EXISTS (SELECT 1 FROM bt_dealer_table_assignment a " +
            "WHERE a.tenant_id=o.tenant_id AND a.store_id=o.store_id AND a.battle_id=o.delivery_battle_id " +
            "AND a.table_id=o.delivery_table_id AND a.dealer_id=#{dealerId} AND a.ended_at IS NULL) " +
            "AND (#{status} IS NULL OR o.status=#{status}) " +
            "AND (#{keyword} IS NULL OR CAST(o.id AS CHAR) LIKE CONCAT('%',#{keyword},'%') " +
            "OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%')) ";

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + DEALER_SCOPE + "ORDER BY o.id DESC LIMIT #{offset},#{limit}")
    List<OrderView> pageForAssignedDealer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
            @Param("dealerId") Long dealerId, @Param("status") Integer status, @Param("keyword") String keyword,
            @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM od_order o JOIN as_player p ON p.id=o.player_id " + DEALER_SCOPE)
    long countForAssignedDealer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
            @Param("dealerId") Long dealerId, @Param("status") Integer status, @Param("keyword") String keyword);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM od_order o JOIN bt_dealer_table_assignment a " +
            "ON a.tenant_id=o.tenant_id AND a.store_id=o.store_id AND a.battle_id=o.delivery_battle_id " +
            "AND a.table_id=o.delivery_table_id AND a.dealer_id=#{dealerId} AND a.ended_at IS NULL " +
            "WHERE o.id=#{orderId} AND o.tenant_id=#{tenantId} AND o.store_id=#{storeId} " +
            "AND o.delivery_type='DRINK_CARD' AND o.deleted_at IS NULL")
    long countDealerOrderAccess(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
            @Param("dealerId") Long dealerId, @Param("orderId") Long orderId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT a.battle_id AS battleId,a.table_id AS tableId,t.table_name AS tableName,b.name AS battleName " +
            "FROM bt_dealer_table_assignment a JOIN bt_battle b ON b.id=a.battle_id " +
            "JOIN bt_battle_table t ON t.id=a.table_id " +
            "WHERE a.tenant_id=#{tenantId} AND a.store_id=#{storeId} AND a.dealer_id=#{dealerId} " +
            "AND a.ended_at IS NULL AND b.deleted_at IS NULL AND t.deleted_at IS NULL " +
            "AND (b.status IN (1,2) OR (b.status=3 AND EXISTS (SELECT 1 FROM od_order o " +
            "WHERE o.tenant_id=a.tenant_id AND o.store_id=a.store_id AND o.delivery_battle_id=a.battle_id " +
            "AND o.delivery_table_id=a.table_id AND o.delivery_type='DRINK_CARD' AND o.status=1 AND o.deleted_at IS NULL))) " +
            "ORDER BY CASE b.status WHEN 2 THEN 0 WHEN 1 THEN 1 ELSE 2 END,a.id DESC LIMIT 1")
    Map<String, Object> currentDealerTable(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
            @Param("dealerId") Long dealerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM od_order o JOIN as_player p ON p.id=o.player_id WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.deleted_at IS NULL " +
            "AND (#{status} IS NULL OR o.status=#{status}) " +
            "AND (#{keyword} IS NULL OR CAST(o.id AS CHAR) LIKE CONCAT('%',#{keyword},'%') OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%'))")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
               @Param("status") Integer status, @Param("keyword") String keyword);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(MAX(id),0) FROM od_order WHERE tenant_id=#{tenantId} AND store_id=#{storeId}")
    long latestOrderId(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.id > #{afterId} " +
            "AND o.delivery_type='DRINK_CARD' AND o.status=1 AND o.deleted_at IS NULL " +
            "ORDER BY o.id ASC LIMIT #{limit}")
    List<OrderView> newDrinkOrders(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                   @Param("afterId") long afterId, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select(VIEW_SQL + "WHERE o.tenant_id=#{tenantId} AND o.store_id=#{storeId} AND o.id > #{afterId} " +
            "AND o.delivery_type='DRINK_CARD' AND o.status=1 AND o.deleted_at IS NULL " +
            "AND EXISTS (SELECT 1 FROM bt_dealer_table_assignment a " +
            "WHERE a.tenant_id=o.tenant_id AND a.store_id=o.store_id AND a.battle_id=o.delivery_battle_id " +
            "AND a.table_id=o.delivery_table_id AND a.dealer_id=#{dealerId} AND a.ended_at IS NULL) " +
            "ORDER BY o.id ASC LIMIT #{limit}")
    List<OrderView> newDrinkOrdersForAssignedDealer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                                    @Param("dealerId") Long dealerId, @Param("afterId") long afterId,
                                                    @Param("limit") int limit);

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
