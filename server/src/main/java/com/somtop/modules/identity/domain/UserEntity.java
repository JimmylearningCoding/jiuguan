package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("id_user")
public class UserEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public String username;
    public String passwordHash;
    public String nickname;
    public String phone;
    public Integer status;
    public LocalDateTime lastLoginAt;
    public String lastLoginIp;
    public String mfaSecret;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public LocalDateTime deletedAt;
    public Integer version;
}
