ALTER TABLE `rk_season` ADD COLUMN `config_json` JSON NULL COMMENT '连续规则/模板积分规则' AFTER `inherit_cap_tier_id`;
ALTER TABLE `rk_tier` ADD COLUMN `tier_code` VARCHAR(64) NULL COMMENT '段位编码' AFTER `season_id`;
ALTER TABLE `rk_tier` ADD COLUMN `sort` INT NOT NULL DEFAULT 0 COMMENT '排序' AFTER `rebuy_chips`;
UPDATE `rk_tier` SET `tier_code`=CONCAT('tier-',id) WHERE `tier_code` IS NULL;
UPDATE `rk_tier` SET `sort`=id WHERE `sort`=0;
