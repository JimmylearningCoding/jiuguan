package com.somtop.modules.order.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("od_order_item")
public class OrderItemEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long orderId;
    public Long itemId;
    public Long skuId;
    public Integer quantity;
    public Long unitPriceCent;
    public Integer refundQty;
    public String snapshotJson;
}
