package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.ItemBatchEntity;
import com.somtop.modules.asset.domain.ItemBatchView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ItemBatchMapper extends BaseMapper<ItemBatchEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.id,b.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,i.unit AS unit,b.quantity,b.remaining,b.batch_no AS batchNo,b.expire_at AS expireAt " +
            "FROM as_item_batch b JOIN it_item i ON i.id=b.item_id " +
            "WHERE b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.player_id=#{playerId} AND b.remaining>0 AND b.deleted_at IS NULL " +
            "AND (b.expire_at IS NULL OR b.expire_at > NOW(3)) ORDER BY b.item_id,b.expire_at IS NULL,b.expire_at,b.id")
    List<ItemBatchView> listUsable(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("playerId") Long playerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_item_batch WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND item_id=#{itemId} " +
            "AND remaining>0 AND deleted_at IS NULL AND (expire_at IS NULL OR expire_at > NOW(3)) ORDER BY expire_at IS NULL,expire_at,id FOR UPDATE")
    List<ItemBatchEntity> lockUsable(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                     @Param("playerId") Long playerId, @Param("itemId") Long itemId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE as_item_batch SET remaining=remaining-#{qty}, updated_at=NOW(3), version=version+1 WHERE id=#{id} AND remaining>=#{qty}")
    int consume(@Param("id") Long id, @Param("qty") Long qty);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT b.id,b.item_id AS itemId,i.name AS itemName,i.item_type AS itemType,i.unit AS unit,b.quantity,b.remaining,b.batch_no AS batchNo,b.expire_at AS expireAt " +
            "FROM as_item_batch b JOIN it_item i ON i.id=b.item_id " +
            "WHERE b.id=#{batchId} AND b.tenant_id=#{tenantId} AND b.store_id=#{storeId} AND b.player_id=#{playerId} " +
            "AND b.remaining>0 AND b.deleted_at IS NULL LIMIT 1")
    ItemBatchView findEditable(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                               @Param("playerId") Long playerId, @Param("batchId") Long batchId);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE as_item_batch SET expire_at=#{expireAt,jdbcType=TIMESTAMP}, updated_at=NOW(3), version=version+1 " +
            "WHERE id=#{batchId} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND player_id=#{playerId} AND deleted_at IS NULL")
    int updateExpiry(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                     @Param("playerId") Long playerId, @Param("batchId") Long batchId,
                     @Param("expireAt") java.time.LocalDateTime expireAt);
}
