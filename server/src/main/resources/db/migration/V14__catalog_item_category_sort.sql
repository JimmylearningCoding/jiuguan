-- 商品配置：商品归属品类 + 手动排序 + 酒卡价/Units 价继续使用 it_sku.units_price
ALTER TABLE `it_item` ADD COLUMN `category_id` BIGINT UNSIGNED NULL COMMENT '所属品类' AFTER `item_type`;
ALTER TABLE `it_item` ADD COLUMN `sort` INT NOT NULL DEFAULT 0 COMMENT '商品排序' AFTER `icon_url`;
ALTER TABLE `it_item` ADD KEY `idx_item_category` (`tenant_id`,`store_id`,`category_id`,`sort`);

-- 演示数据归类；未匹配的保留未分类
UPDATE `it_item` SET `category_id`=(SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='精酿' LIMIT 1)
 WHERE tenant_id=1 AND store_id=11 AND (name LIKE '%精酿%' OR name LIKE '%啤酒%' OR name LIKE '%套餐%');
UPDATE `it_item` SET `category_id`=(SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='威士忌' LIMIT 1)
 WHERE tenant_id=1 AND store_id=11 AND (name LIKE '%洋酒%' OR name LIKE '%威士忌%');
UPDATE `it_item` SET `category_id`=(SELECT id FROM `it_category` WHERE tenant_id=1 AND store_id=11 AND name='软饮' LIMIT 1)
 WHERE tenant_id=1 AND store_id=11 AND item_type IN ('PRODUCT') AND category_id IS NULL;
UPDATE `it_item` SET `sort`=id WHERE tenant_id=1 AND store_id=11;

-- 酒卡价示例（Units；1000 Units = 1 张酒卡）
UPDATE `it_sku` SET `units_price`=5000 WHERE tenant_id=1 AND store_id=11 AND item_id=1004 AND units_price IS NULL;
UPDATE `it_sku` SET `units_price`=1000 WHERE tenant_id=1 AND store_id=11 AND item_id=1001 AND units_price IS NULL;
