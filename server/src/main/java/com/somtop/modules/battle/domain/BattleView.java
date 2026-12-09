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
}
