package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("id_customer")
public class CustomerEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public String phone;
    public String nickname;
    public String avatarUrl;
    public String passwordHash;
    public Integer registrationCompleted;
    public Integer passwordOnly;
    public Integer status;
    public LocalDateTime lastLoginAt;
}
