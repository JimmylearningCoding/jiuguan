package com.somtop.modules.battle.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bt_template")
public class BattleTemplateEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Integer modelId;
    public Long tenantId;
    public Long storeId;
    public String name;
    public String code;
    public String battleType;
    public String tableMode;
    public Integer status;
    public Integer templateVersion;
    public String configJson;
}
