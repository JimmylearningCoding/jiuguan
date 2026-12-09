package com.somtop.modules.asset.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.asset.domain.DebtLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DebtLogMapper extends BaseMapper<DebtLogEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM as_debt_log WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND debt_id=#{debtId} AND deleted_at IS NULL ORDER BY id")
    List<DebtLogEntity> listByDebt(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("debtId") Long debtId);
}
