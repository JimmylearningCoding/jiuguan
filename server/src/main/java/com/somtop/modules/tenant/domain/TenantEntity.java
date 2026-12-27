package com.somtop.modules.tenant.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;

@TableName("tn_tenant")
public class TenantEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public String name;
    public String brandName;
    public String code;
    public String contactName;
    public String contactPhone;
    public Long planId;
    public Integer status;
    public LocalDate expireAt;
}
