package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bt_booth")
public class BoothEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public String name;
    public Integer sort;
    public Integer status;
}
