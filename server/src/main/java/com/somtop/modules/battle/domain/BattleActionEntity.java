package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("bt_battle_action")
public class BattleActionEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long battleId;
    public Long playerId;
    public String actionType;
    public String payloadJson;
    public Long operatorId;
    public String idempotencyKey;
    public LocalDateTime createdAt;
}
