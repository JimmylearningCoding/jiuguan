package com.somtop.modules.player.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_player")
public class PlayerEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public String sid;
    public Long customerId;
    public String name;
    public String phone;
    public String avatarUrl;
    public Integer status;
    public Integer specialScore;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public Integer version;
}
