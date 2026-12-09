package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("as_wallet")
public class WalletEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Long principalCent;
    public Long bonusCent;
    public Long frozenCent;
    public Integer version;
}
