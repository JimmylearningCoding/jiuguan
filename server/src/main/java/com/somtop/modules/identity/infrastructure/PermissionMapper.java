package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.PermissionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PermissionMapper extends BaseMapper<PermissionEntity> {
    @Select("SELECT * FROM id_permission WHERE deleted_at IS NULL ORDER BY sort, id")
    List<PermissionEntity> listAll();
}
