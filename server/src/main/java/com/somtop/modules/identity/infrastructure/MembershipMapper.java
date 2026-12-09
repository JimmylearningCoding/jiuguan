package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.MembershipEntity;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.domain.UserView;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MembershipMapper extends BaseMapper<MembershipEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT m.id AS membershipId, m.store_id AS storeId, m.role_id AS roleId, " +
            "r.role_key AS roleKey, r.role_name AS roleName, m.display_name AS displayName " +
            "FROM id_membership m JOIN id_role r ON r.id=m.role_id " +
            "WHERE m.tenant_id=#{tenantId} AND m.user_id=#{userId} AND m.status=1 AND r.status=1 AND m.deleted_at IS NULL " +
            "ORDER BY m.store_id, r.id")
    List<MembershipView> listByUser(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM id_membership WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND user_id=#{userId} AND status=1 AND deleted_at IS NULL")
    int countMembership(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("userId") Long userId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM id_membership WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND role_id=#{roleId} AND status=1 AND deleted_at IS NULL")
    int countByRole(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("roleId") Long roleId);

    @Update("UPDATE id_membership SET deleted_at=NOW(3),status=0,updated_at=NOW(3) WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND user_id=#{userId} AND deleted_at IS NULL")
    int removeMembership(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("userId") Long userId);

    @Update("UPDATE id_membership SET role_id=#{roleId}, updated_at=NOW(3) WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND user_id=#{userId} AND deleted_at IS NULL")
    int updateRole(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                   @Param("userId") Long userId, @Param("roleId") Long roleId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT DISTINCT rp.permission_key FROM id_role_permission rp " +
            "JOIN id_membership m ON m.role_id=rp.role_id AND m.tenant_id=rp.tenant_id AND m.store_id=rp.store_id " +
            "JOIN id_role r ON r.id=m.role_id AND r.status=1 " +
            "WHERE m.tenant_id=#{tenantId} AND m.store_id=#{storeId} AND m.user_id=#{userId} " +
            "AND m.status=1 AND m.deleted_at IS NULL")
    List<String> listPermissions(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                 @Param("userId") Long userId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT u.id, u.username, u.nickname, u.phone, u.status, u.created_at AS createdAt, " +
            "u.last_login_ip AS loginIp, u.last_login_at AS loginDate, m.id AS membershipId, " +
            "m.role_id AS roleId, r.role_key AS roleKey, r.role_name AS roleName, m.display_name AS displayName " +
            "FROM id_membership m JOIN id_user u ON u.id=m.user_id JOIN id_role r ON r.id=m.role_id " +
            "WHERE m.tenant_id=#{tenantId} AND m.store_id=#{storeId} AND m.status=1 AND m.deleted_at IS NULL " +
            "ORDER BY u.id")
    List<UserView> listUsers(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
