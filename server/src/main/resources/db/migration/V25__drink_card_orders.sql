-- P05：饮品规格明确使用哪一种酒卡；订单保存核销快照，不计现金营收。
ALTER TABLE `it_sku`
  ADD COLUMN `drink_card_item_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '饮品结算酒卡道具' AFTER `units_price`;

ALTER TABLE `od_order`
  ADD COLUMN `drink_card_item_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '酒卡核销道具快照' AFTER `total_cent`,
  ADD COLUMN `drink_card_units` BIGINT NOT NULL DEFAULT 0 COMMENT '酒卡核销Units快照' AFTER `drink_card_item_id`,
  ADD KEY `idx_order_drink_card` (`tenant_id`,`store_id`,`drink_card_item_id`);

-- 已配置 Units 的旧普通商品沿用本店核心酒卡；不新增商品、订单或资产。
UPDATE `it_sku` s
JOIN `it_item` product ON product.id=s.item_id AND product.tenant_id=s.tenant_id AND product.store_id=s.store_id
JOIN `it_item` card ON card.tenant_id=s.tenant_id AND card.store_id=s.store_id AND card.item_type='DRINK_CARD' AND card.is_core=1 AND card.deleted_at IS NULL
SET s.drink_card_item_id=card.id
WHERE product.item_type='PRODUCT' AND product.deleted_at IS NULL AND s.units_price>0 AND s.deleted_at IS NULL;

-- 演示发牌员可进入饮品订单页；接口仍分别校验 order:view/order:deliver。
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.tenant_id,r.store_id,r.id,'dealer:drink'
FROM `id_role` r
WHERE r.tenant_id=1 AND r.store_id=11 AND r.role_key='DEALER';
