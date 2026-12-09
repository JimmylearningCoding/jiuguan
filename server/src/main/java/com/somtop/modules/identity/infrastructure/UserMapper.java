package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.UserEntity;
import org.apache.ibatis.annotations.*;

@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_user WHERE tenant_id=#{tenantId} AND username=#{username} AND deleted_at IS NULL LIMIT 1")
    UserEntity findForLogin(@Param("tenantId") Long tenantId, @Param("username") String username);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_user WHERE id=#{id} AND deleted_at IS NULL")
    UserEntity findByIdIgnoreTenant(@Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE id_user SET last_login_at=NOW(3), last_login_ip=#{ip} WHERE id=#{id}")
    int touchLogin(@Param("id") Long id, @Param("ip") String ip);

    @Update("UPDATE id_user SET password_hash=#{hash}, updated_at=NOW(3), version=version+1 WHERE id=#{id} AND tenant_id=#{tenantId}")
    int resetPassword(@Param("id") Long id, @Param("tenantId") Long tenantId, @Param("hash") String hash);
}
