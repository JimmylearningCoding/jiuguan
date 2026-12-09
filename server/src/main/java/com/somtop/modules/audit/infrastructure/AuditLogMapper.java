package com.somtop.modules.audit.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.audit.domain.AuditLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLogEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM sys_audit_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}")
    List<AuditLogEntity> page(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                              @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM sys_audit_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND deleted_at IS NULL")
    long count(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId);
}
