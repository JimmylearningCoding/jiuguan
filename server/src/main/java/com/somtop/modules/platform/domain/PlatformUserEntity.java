package com.somtop.modules.platform.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("pf_user")
public class PlatformUserEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public String username;
    public String passwordHash;
    public String name;
    public String phone;
    public Integer status;
    public String mfaSecret;
    public LocalDateTime lastLoginAt;
}
