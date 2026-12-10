-- P06：参赛玩家当前筹码与 Add-on 次数。历史记录保持 0，不回填或改动既有比赛。
ALTER TABLE `bt_battle_player`
  ADD COLUMN `chips` BIGINT NOT NULL DEFAULT 0 COMMENT '当前记录筹码；Rebuy 前须为 0' AFTER `status`,
  ADD COLUMN `add_on_count` INT NOT NULL DEFAULT 0 COMMENT 'Add-on 次数' AFTER `rebuy_count`;
