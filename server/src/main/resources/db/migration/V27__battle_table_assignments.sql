-- P06 暂定规则：荷官自行认领比赛牌桌，店长/老板交接或撤销。
-- 仅作为现场写权限和审计事实，不作为按桌工资或逐桌工时。
CREATE TABLE IF NOT EXISTS `bt_dealer_table_assignment` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id` BIGINT UNSIGNED NOT NULL COMMENT '租户ID',
  `store_id` BIGINT UNSIGNED NOT NULL COMMENT '门店ID',
  `battle_id` BIGINT UNSIGNED NOT NULL COMMENT '比赛',
  `table_id` BIGINT UNSIGNED NOT NULL COMMENT '比赛牌桌',
  `dealer_id` BIGINT UNSIGNED NOT NULL COMMENT '主荷官',
  `assigned_by` BIGINT UNSIGNED NOT NULL COMMENT '认领/交接操作人',
  `source` VARCHAR(24) NOT NULL COMMENT 'SELF_CLAIM/MANAGER_TRANSFER',
  `started_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上岗开始',
  `ended_at` DATETIME(3) DEFAULT NULL COMMENT '上岗结束；NULL 为当前有效',
  `ended_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '交接/撤销操作人',
  `end_reason` VARCHAR(255) DEFAULT NULL COMMENT '结束原因',
  `active_table_key` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `ended_at` IS NULL THEN `table_id` ELSE NULL END) STORED COMMENT '有效认领唯一键',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active_dealer_table` (`tenant_id`,`store_id`,`active_table_key`),
  KEY `idx_assignment_battle` (`tenant_id`,`store_id`,`battle_id`,`table_id`,`started_at`),
  KEY `idx_assignment_dealer` (`tenant_id`,`store_id`,`dealer_id`,`started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='荷官牌桌认领及交接历史；不作为工资工时';
