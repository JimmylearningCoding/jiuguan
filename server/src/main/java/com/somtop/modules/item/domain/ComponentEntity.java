package com.somtop.modules.item.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("it_component")
public class ComponentEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long packageItemId;
    public Long compItemId;
    public String compType;
    public Integer quantity;
    public Integer expireDays;
}
