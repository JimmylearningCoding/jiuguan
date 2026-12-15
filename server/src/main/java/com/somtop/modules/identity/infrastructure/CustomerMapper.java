package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.CustomerEntity;
import org.apache.ibatis.annotations.*;

@Mapper
public interface CustomerMapper extends BaseMapper<CustomerEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_customer WHERE tenant_id=#{tenantId} AND phone=#{phone} AND deleted_at IS NULL LIMIT 1")
    CustomerEntity findByPhone(@Param("tenantId") Long tenantId, @Param("phone") String phone);

    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO id_customer(tenant_id,phone,nickname,status,registration_completed) VALUES(#{tenantId},#{phone},#{nickname},1,0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertCustomer(CustomerEntity customer);

    @Update("UPDATE id_customer SET nickname=#{nickname},avatar_url=#{avatarUrl},password_hash=#{passwordHash},registration_completed=1,updated_at=NOW(3) WHERE id=#{id} AND deleted_at IS NULL")
    int completeRegistration(@Param("id") Long id, @Param("nickname") String nickname,
                             @Param("avatarUrl") String avatarUrl, @Param("passwordHash") String passwordHash);

    @Update("UPDATE id_customer SET password_hash=#{passwordHash},updated_at=NOW(3),version=version+1 WHERE id=#{id} AND deleted_at IS NULL")
    int updatePassword(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE id_customer SET last_login_at=NOW(3) WHERE id=#{id}")
    int touchLogin(@Param("id") Long id);
}
