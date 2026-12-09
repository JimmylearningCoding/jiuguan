package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.RoleEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface RoleMapper extends BaseMapper<RoleEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_role WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY id")
    List<RoleEntity> listByStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT permission_key FROM id_role_permission WHERE role_id=#{roleId} AND deleted_at IS NULL ORDER BY permission_key")
    List<String> listPermissions(@Param("roleId") Long roleId);

    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO id_role_permission(tenant_id,store_id,role_id,permission_key) " +
            "SELECT tenant_id,#{newStoreId},#{newRoleId},permission_key FROM id_role_permission " +
            "WHERE role_id=#{oldRoleId} AND deleted_at IS NULL")
    int copyPermissions(@Param("oldRoleId") Long oldRoleId, @Param("newRoleId") Long newRoleId,
                        @Param("newStoreId") Long newStoreId);

    @Delete("DELETE FROM id_role_permission WHERE role_id=#{roleId}")
    int clearPermissions(@Param("roleId") Long roleId);

    @Insert("INSERT INTO id_role_permission(tenant_id,store_id,role_id,permission_key) VALUES(#{tenantId},#{storeId},#{roleId},#{permissionKey})")
    int addPermission(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                      @Param("roleId") Long roleId, @Param("permissionKey") String permissionKey);

    @Update("UPDATE id_role SET status=#{status},updated_at=NOW(3) WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    int updateStatus(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("status") Integer status);

    @Update("UPDATE id_role SET deleted_at=NOW(3),updated_at=NOW(3) WHERE id=#{id} AND tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    int softDelete(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("storeId") Long storeId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_role WHERE id=#{id} AND deleted_at IS NULL")
    RoleEntity findByIdIgnoreTenant(@Param("id") Long id);
}
