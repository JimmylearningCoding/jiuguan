package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("id_role")
public class RoleEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public String roleKey;
    public String roleName;
    public String terminal;
    public Integer isBuiltin;
    public Integer status;
}
