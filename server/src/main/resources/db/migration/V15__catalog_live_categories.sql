-- 对齐线上商品配置的门店品类：精酿 / 啤酒 / 软饮 / 威士忌
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'精酿',50,1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='精酿');
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'啤酒',70,1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='啤酒');
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'软饮',80,1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='软饮');
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'威士忌',90,1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='威士忌');

SET @c_jing := (SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='精酿' LIMIT 1);
SET @c_beer := (SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='啤酒' LIMIT 1);
SET @c_soft := (SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='软饮' LIMIT 1);
SET @c_whisky := (SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='威士忌' LIMIT 1);

UPDATE `it_item` SET `category_id`=@c_jing WHERE tenant_id=1 AND store_id=11 AND category_id IS NULL AND (item_type='PACKAGE' OR name LIKE '%精酿%');
UPDATE `it_item` SET `category_id`=@c_beer WHERE tenant_id=1 AND store_id=11 AND category_id IS NULL AND name LIKE '%啤酒%';
UPDATE `it_item` SET `category_id`=@c_soft WHERE tenant_id=1 AND store_id=11 AND category_id IS NULL AND (name LIKE '%水%' OR name LIKE '%可乐%' OR name LIKE '%雪碧%' OR name LIKE '%柠檬%' OR name LIKE '%红牛%' OR name LIKE '%椰子%' OR name LIKE '%橙汁%');
UPDATE `it_item` SET `category_id`=@c_whisky WHERE tenant_id=1 AND store_id=11 AND category_id IS NULL AND (name LIKE '%洋酒%' OR name LIKE '%威士忌%');

-- 旧分类隐藏，保留历史引用
UPDATE `it_category` SET `status`=0 WHERE tenant_id=1 AND store_id=11 AND name IN ('酒水券','酒卡','套餐','商品');
