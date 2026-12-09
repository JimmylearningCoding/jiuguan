package com.somtop.modules.item.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("it_sku")
public class SkuEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long itemId;
    public String skuCode;
    public String specsJson;
    public Long cashPriceCent;
    public Long unitsPrice;
    public Long drinkCardItemId;
}
