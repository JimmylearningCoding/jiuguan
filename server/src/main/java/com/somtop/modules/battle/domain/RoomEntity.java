package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;

import java.time.LocalDateTime;

@TableName("bt_room")
public class RoomEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Integer tableNo;
    public Long tenantId;
    public Long storeId;
    public String name;
    public Integer seatCount;
    public Integer status;
    public Long createdBy;
    @TableField(exist=false) public String createAdminName;
    @TableField(exist=false) public LocalDateTime createTime;
}
