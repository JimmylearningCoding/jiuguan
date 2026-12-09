package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;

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
    public LocalDateTime expectedStartAt;
    public String remark;
    public LocalDateTime endTime;
    public LocalDateTime settledAt;
    public String voidReason;
    public String snapshotJson;
    public LocalDateTime createdAt;
    public Long createdBy;
    public Integer version;
    @TableField(exist=false) public String templateName;
    @TableField(exist=false) public String templateType;
    @TableField(exist=false) public String templateCode;
    @TableField(exist=false) public String createdByName;
    @TableField(exist=false) public String tableNames;
    @TableField(exist=false) public Integer pendingCount;
    @TableField(exist=false) public Integer confirmedCount;
}
