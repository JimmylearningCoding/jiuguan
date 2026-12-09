package com.somtop.modules.battle.infrastructure;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.battle.domain.BattleActionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BattleActionMapper extends BaseMapper<BattleActionEntity> {
    @Select("SELECT * FROM bt_battle_action WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    BattleActionEntity findByIdem(@Param("key") String key);
}
