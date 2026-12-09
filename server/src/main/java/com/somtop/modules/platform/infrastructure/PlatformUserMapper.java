package com.somtop.modules.platform.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.platform.domain.PlatformUserEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PlatformUserMapper extends BaseMapper<PlatformUserEntity> {
    @Select("SELECT * FROM pf_user WHERE username=#{username} AND deleted_at IS NULL LIMIT 1")
    PlatformUserEntity findForLogin(@Param("username") String username);

    @Update("UPDATE pf_user SET last_login_at=NOW(3) WHERE id=#{id}")
    int touchLogin(@Param("id") Long id);
}
