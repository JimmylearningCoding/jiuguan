package com.somtop.modules.payment.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.payment.domain.RefundEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RefundMapper extends BaseMapper<RefundEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_refund WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND order_id=#{orderId} AND status=1 AND deleted_at IS NULL ORDER BY id")
    List<RefundEntity> listByOrder(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("orderId") Long orderId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(SUM(amount_cent),0) FROM pm_refund WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND order_id=#{orderId} AND status=1 AND deleted_at IS NULL")
    long refunded(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("orderId") Long orderId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_refund WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    RefundEntity findByIdem(@Param("key") String key);
}
