package com.somtop.modules.item.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("mk_recharge_tier")
public class RechargeTierEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long amountCent;
    public Long bonusCent;
    public Integer bonusDays;
    public Integer enabled;
    public Integer sort;
}
