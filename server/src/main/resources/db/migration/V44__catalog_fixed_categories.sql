-- 商品配置：品类固定为 套餐 / 精酿 / 啤酒 / 软饮；移除旧券商品入口。
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'套餐',10,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='套餐' AND deleted_at IS NULL);
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'精酿',20,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='精酿' AND deleted_at IS NULL);
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'啤酒',30,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='啤酒' AND deleted_at IS NULL);
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'软饮',40,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='软饮' AND deleted_at IS NULL);

UPDATE `it_category` SET `sort`=10,`status`=1,`deleted_at`=NULL,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name='套餐';
UPDATE `it_category` SET `sort`=20,`status`=1,`deleted_at`=NULL,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name='精酿';
UPDATE `it_category` SET `sort`=30,`status`=1,`deleted_at`=NULL,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name='啤酒';
UPDATE `it_category` SET `sort`=40,`status`=1,`deleted_at`=NULL,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name='软饮';

-- 把正在使用的套餐归到“套餐”，百威归到“啤酒”。
UPDATE `it_item` SET `category_id`=(SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='套餐' AND deleted_at IS NULL LIMIT 1),`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND item_type='PACKAGE' AND name='198元体验套餐' AND deleted_at IS NULL;
UPDATE `it_item` SET `category_id`=(SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='啤酒' AND deleted_at IS NULL LIMIT 1),`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND item_type='PRODUCT' AND name='百威' AND deleted_at IS NULL;

-- 旧券资产保留给历史段位奖励，但不再作为商品售卖/入口展示。
UPDATE `it_item` SET `sell_status`=0,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND item_type='TICKET' AND deleted_at IS NULL;
-- 旧“双人畅饮套餐”是 ticket 套餐，无历史订单，归档。
UPDATE `it_item` SET `sell_status`=0,`deleted_at`=COALESCE(`deleted_at`,NOW(3)),`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND item_type='PACKAGE' AND name='双人畅饮套餐';
-- 其余品类归档。
UPDATE `it_category` SET `status`=0,`deleted_at`=COALESCE(`deleted_at`,NOW(3)),`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name NOT IN ('套餐','精酿','啤酒','软饮');
