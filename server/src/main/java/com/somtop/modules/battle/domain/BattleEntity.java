package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("bt_battle")
public class BattleEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long templateId;
    public Integer templateVersion;
    public String name;
    public Integer status;
    public String roomName;
    public LocalDateTime openTime;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public LocalDateTime settledAt;
    public String voidReason;
    public String snapshotJson;
    public LocalDateTime createdAt;
    public Integer version;
}
