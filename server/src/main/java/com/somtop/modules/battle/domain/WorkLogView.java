package com.somtop.modules.battle.domain;

import java.time.LocalDateTime;

public class WorkLogView {
    public Long id;
    public Long battleId;
    public String battleName;
    public Integer battleStatus;
    public Long dealerId;
    public String dealerName;
    public Integer minutes;
    public Integer status;
    public LocalDateTime createdAt;
}
