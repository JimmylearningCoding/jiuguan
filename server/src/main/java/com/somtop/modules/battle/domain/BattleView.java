package com.somtop.modules.battle.domain;

import java.time.LocalDateTime;

public class BattleView {
    public Long id;
    public String name;
    public Integer status;
    public String templateName;
    public String roomName;
    public LocalDateTime openTime;
    public LocalDateTime startTime;
    public Integer playerCount;
    public Integer tableCount;
    public String battleType;
    public String templateCode;
    public Integer templateVersion;
    public String tableNames;
    public java.time.LocalDateTime expectedStartAt;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime settledAt;
    public java.time.LocalDateTime endTime;
    public String createdByName;
    public Integer pendingCount;
    public Integer confirmedCount;
    public String remark;
}
