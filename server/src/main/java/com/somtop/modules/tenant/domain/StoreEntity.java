package com.somtop.modules.tenant.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("tn_store")
public class StoreEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public String name;
    public String address;
    public String logoUrl;
    public String bannerUrl;
    public Integer status;
    public String settingsJson;
}
