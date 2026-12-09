ALTER TABLE `bt_template` ADD COLUMN `model_id` INT NULL COMMENT '门店内模板编号' AFTER `id`;
UPDATE `bt_template` t
JOIN (
  SELECT id, ROW_NUMBER() OVER (PARTITION BY tenant_id, store_id ORDER BY id) AS rn
  FROM `bt_template` WHERE deleted_at IS NULL
) x ON x.id = t.id
SET t.model_id = x.rn
WHERE t.model_id IS NULL;
ALTER TABLE `bt_template` ADD UNIQUE KEY `uk_template_model` (`tenant_id`,`store_id`,`model_id`);
