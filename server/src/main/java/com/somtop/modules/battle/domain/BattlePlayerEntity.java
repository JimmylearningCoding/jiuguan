package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("bt_battle_player")
public class BattlePlayerEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long battleId;
    public Long playerId;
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
    public Integer version;
}
