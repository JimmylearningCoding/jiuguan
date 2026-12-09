package com.somtop.modules.platform.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.platform.domain.PlatformAuditEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PlatformAuditMapper extends BaseMapper<PlatformAuditEntity> {
    @Select("SELECT * FROM pf_audit WHERE deleted_at IS NULL ORDER BY id DESC LIMIT #{limit}")
    List<PlatformAuditEntity> recent(int limit);
}
