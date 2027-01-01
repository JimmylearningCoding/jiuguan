package com.somtop.modules.player.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.domain.PlayerView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface PlayerMapper extends BaseMapper<PlayerEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT p.id,p.tenant_id AS tenantId,p.store_id AS storeId,p.sid,p.customer_id AS customerId,p.name,p.phone,p.avatar_url AS avatarUrl,p.status,p.special_score AS specialScore," +
            "w.principal_cent AS principalCent,w.bonus_cent AS bonusCent,w.frozen_cent AS frozenCent,p.created_at AS createdAt " +
            "FROM as_player p LEFT JOIN as_wallet w ON w.tenant_id=p.tenant_id AND w.store_id=p.store_id AND w.player_id=p.id " +
            "WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.deleted_at IS NULL " +
            "AND (#{keyword} IS NULL OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%') OR p.phone LIKE CONCAT('%',#{keyword},'%')) " +
            "ORDER BY p.id DESC LIMIT #{offset},#{limit}")
    List<PlayerView> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                          @Param("keyword") String keyword, @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM as_player p WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.deleted_at IS NULL " +
            "AND (#{keyword} IS NULL OR p.sid LIKE CONCAT('%',#{keyword},'%') OR p.name LIKE CONCAT('%',#{keyword},'%') OR p.phone LIKE CONCAT('%',#{keyword},'%'))")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("keyword") String keyword);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT p.id,p.tenant_id AS tenantId,p.store_id AS storeId,p.sid,p.customer_id AS customerId,p.name,p.phone,p.avatar_url AS avatarUrl,p.status,p.special_score AS specialScore," +
            "w.principal_cent AS principalCent,w.bonus_cent AS bonusCent,w.frozen_cent AS frozenCent,p.created_at AS createdAt " +
            "FROM as_player p LEFT JOIN as_wallet w ON w.tenant_id=p.tenant_id AND w.store_id=p.store_id AND w.player_id=p.id " +
            "WHERE p.tenant_id=#{tenantId} AND p.store_id=#{storeId} AND p.sid=#{sid} AND p.deleted_at IS NULL LIMIT 1")
    PlayerView findBySid(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("sid") String sid);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND sid=#{sid} AND deleted_at IS NULL LIMIT 1")
    PlayerEntity findEntityBySid(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("sid") String sid);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND phone=#{phone} AND customer_id IS NULL AND deleted_at IS NULL ORDER BY id DESC LIMIT 1")
    PlayerEntity findUnboundByPhone(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("phone") String phone);

    @Update("UPDATE as_player SET customer_id=#{customerId},updated_at=NOW(3) WHERE id=#{playerId} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND customer_id IS NULL AND deleted_at IS NULL " +
            "AND EXISTS(SELECT 1 FROM id_customer c WHERE c.id=#{customerId} AND c.tenant_id=#{tenantId} AND c.password_only=0 AND c.deleted_at IS NULL)")
    int bindCustomer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                     @Param("playerId") Long playerId, @Param("customerId") Long customerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND customer_id=#{customerId} AND deleted_at IS NULL LIMIT 1")
    PlayerEntity findByCustomer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("customerId") Long customerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND customer_id=#{customerId} AND deleted_at IS NULL LIMIT 1 FOR UPDATE")
    PlayerEntity lockByCustomer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("customerId") Long customerId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM as_player WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND sid=#{sid} AND deleted_at IS NULL")
    int countBySid(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("sid") String sid);
}
