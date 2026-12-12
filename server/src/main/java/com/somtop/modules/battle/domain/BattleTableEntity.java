package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bt_battle_table")
public class BattleTableEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long battleId;
    public Long roomId;
    public String tableName;
    public Integer seatCount;
    public java.time.LocalDateTime closedAt;
    public Long closedBy;
}
