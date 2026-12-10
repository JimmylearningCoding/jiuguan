package com.somtop.modules.battle.domain;

import java.time.LocalDateTime;

public class BattlePlayerView {
    public Long id;
    public Long playerId;
    public String sid;
    public String name;
    public String phone;
    public String avatarUrl;
    public Long tableId;
    public Integer seatNo;
    public Integer status;
    public Long chips;
    public Integer rebuyCount;
    public Integer addOnCount;
    public Integer rankNo;
    public Integer score;
    public String ticketStatus;
    public LocalDateTime joinedAt;
    public LocalDateTime seatedAt;
}
