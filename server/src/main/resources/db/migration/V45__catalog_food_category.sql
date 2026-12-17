-- 商品配置新增“食品”品类。
INSERT INTO `it_category` (`tenant_id`,`store_id`,`name`,`sort`,`status`)
SELECT 1,11,'食品',50,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='食品');

UPDATE `it_category` SET `sort`=50,`status`=1,`deleted_at`=NULL,`updated_at`=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND name='食品' AND deleted_at IS NULL;
