ALTER TABLE `bt_room` ADD COLUMN `table_no` INT NULL COMMENT '门店内牌桌编号' AFTER `id`;
UPDATE `bt_room` SET `table_no`=`id` WHERE `table_no` IS NULL;
ALTER TABLE `bt_room` ADD UNIQUE KEY `uk_room_table_no` (`tenant_id`,`store_id`,`table_no`);

ALTER TABLE `bt_booth` ADD COLUMN `booth_no` INT NULL COMMENT '门店内卡座编号' AFTER `id`;
UPDATE `bt_booth` b JOIN (
  SELECT id, ROW_NUMBER() OVER (PARTITION BY tenant_id, store_id ORDER BY sort,id) AS rn FROM `bt_booth` WHERE deleted_at IS NULL
) x ON x.id=b.id SET b.booth_no=x.rn WHERE b.booth_no IS NULL;
ALTER TABLE `bt_booth` ADD UNIQUE KEY `uk_booth_no` (`tenant_id`,`store_id`,`booth_no`);

ALTER TABLE `bt_battle` ADD COLUMN `expected_start_at` DATETIME(3) NULL COMMENT '预计开局' AFTER `start_time`;
ALTER TABLE `bt_battle` ADD COLUMN `remark` VARCHAR(255) NULL COMMENT '备注' AFTER `void_reason`;
UPDATE `bt_battle` SET `expected_start_at`=`start_time` WHERE `expected_start_at` IS NULL AND `start_time` IS NOT NULL;
