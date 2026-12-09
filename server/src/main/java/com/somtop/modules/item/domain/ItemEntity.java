package com.somtop.modules.item.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("it_item")
public class ItemEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public String itemType;
    public Long categoryId;
    public String name;
    public String unit;
    public String description;
    public String iconUrl;
    public Integer sort;
    public Integer sellStatus;
    public Integer isCore;
}
