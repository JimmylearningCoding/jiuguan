package com.somtop.modules.order.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.order.domain.OrderItemEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItemEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM od_order_item WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND order_id=#{orderId} AND deleted_at IS NULL ORDER BY id")
    List<OrderItemEntity> listByOrder(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("orderId") Long orderId);
}
