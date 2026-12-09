package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("id_permission")
public class PermissionEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public String permissionKey;
    public String permissionName;
    public String terminal;
    public String parentKey;
    public Integer sort;
}
