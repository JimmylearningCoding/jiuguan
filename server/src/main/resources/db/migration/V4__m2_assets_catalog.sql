-- ============================================================
-- M2: 玩家资产 / 商品套餐 / 酒卡 / 充值
-- 金额单位：分；酒卡单位：Units（1000=1张）
-- ============================================================

-- M2 权限点
INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(226,'player:create','新增玩家','ADMIN',62),
(227,'player:update','编辑玩家','ADMIN',63),
(228,'catalog:view','查看商品/套餐','ADMIN',64),
(229,'catalog:update','编辑商品/套餐','ADMIN',65),
(230,'recharge:view','查看充值','ADMIN',66),
(231,'recharge:create','充值登记','ADMIN',67);

-- 老板全部；店长经营；荷官可建玩家/看商品
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,101,`permission_key` FROM `id_permission` WHERE `permission_key` IN
('player:create','player:update','catalog:view','catalog:update','recharge:view','recharge:create');
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,102,'player:create'),(1,11,102,'player:update'),(1,11,102,'catalog:view'),(1,11,102,'catalog:update'),
(1,11,102,'recharge:view'),(1,11,102,'recharge:create'),
(1,11,103,'player:create'),(1,11,103,'player:update'),(1,11,103,'catalog:view'),(1,11,103,'recharge:view');

-- 品类
INSERT IGNORE INTO `it_category` (`id`,`tenant_id`,`store_id`,`name`,`sort`,`status`) VALUES
(1,1,11,'酒水券',10,1),
(2,1,11,'酒卡',20,1),
(3,1,11,'套餐',30,1),
(4,1,11,'商品',40,1);

-- 商品/券/卡/套餐
INSERT IGNORE INTO `it_item` (`id`,`tenant_id`,`store_id`,`item_type`,`name`,`unit`,`description`,`sell_status`,`is_core`) VALUES
(1001,1,11,'TICKET','精酿啤酒券','张','门店精酿啤酒兑换券',1,1),
(1002,1,11,'TICKET','洋酒券','张','指定洋酒兑换券',1,1),
(1003,1,11,'DRINK_CARD','酒卡','张','1000 Units = 1 张；支持 0.5 张',1,1),
(1004,1,11,'PRODUCT','矿泉水','瓶','常温水',1,0),
(1005,1,11,'PACKAGE','双人畅饮套餐','份','2 张精酿券 + 2 瓶水',1,0);

-- SKU/价格
INSERT IGNORE INTO `it_sku` (`id`,`tenant_id`,`store_id`,`item_id`,`sku_code`,`cash_price_cent`,`units_price`) VALUES
(2001,1,11,1001,'TICKET-BEER',3800,NULL),
(2002,1,11,1002,'TICKET-SPIRIT',5800,NULL),
(2003,1,11,1003,'CARD-1000',100000,NULL),
(2004,1,11,1004,'WATER',500,NULL),
(2005,1,11,1005,'PKG-DOUBLE',19800,NULL);

-- 套餐 BOM
INSERT IGNORE INTO `it_component` (`id`,`tenant_id`,`store_id`,`package_item_id`,`comp_item_id`,`comp_type`,`quantity`,`expire_days`) VALUES
(3001,1,11,1005,1001,'TICKET',2,30),
(3002,1,11,1005,1004,'PRODUCT',2,30);

-- 充值档位
INSERT IGNORE INTO `mk_recharge_tier` (`id`,`tenant_id`,`store_id`,`amount_cent`,`bonus_cent`,`bonus_days`,`enabled`,`sort`) VALUES
(1,1,11,10000,2000,30,1,10),
(2,1,11,50000,10000,30,1,20),
(3,1,11,100000,30000,60,1,30);

-- 演示玩家（顾客 1 关联）
INSERT IGNORE INTO `as_player` (`id`,`tenant_id`,`store_id`,`sid`,`customer_id`,`name`,`phone`,`status`,`special_score`) VALUES
(1,1,11,'1005204',1,'ST-筹码收集者','13800000000',1,0);

INSERT IGNORE INTO `id_customer_store` (`tenant_id`,`store_id`,`customer_id`,`player_id`,`last_login_at`) VALUES
(1,11,1,1,NOW(3));

INSERT IGNORE INTO `as_wallet` (`id`,`tenant_id`,`store_id`,`player_id`,`principal_cent`,`bonus_cent`,`frozen_cent`) VALUES
(1,1,11,1,100000,10000,0);

INSERT IGNORE INTO `as_bonus_batch` (`id`,`tenant_id`,`store_id`,`player_id`,`amount_cent`,`remaining_cent`,`source`,`expire_at`) VALUES
(1,1,11,1,10000,10000,'RECHARGE','2027-12-31 23:59:59');

INSERT IGNORE INTO `as_item_batch` (`id`,`tenant_id`,`store_id`,`player_id`,`item_id`,`quantity`,`remaining`,`batch_no`,`expire_at`) VALUES
(1,1,11,1,1001,10,10,'SEED-TICKET',NULL),
(2,1,11,1,1003,5000,5000,'SEED-CARD',NULL);

INSERT IGNORE INTO `as_debt` (`id`,`tenant_id`,`store_id`,`player_id`,`biz_type`,`biz_id`,`amount_cent`,`paid_cent`,`status`,`remark`) VALUES
(1,1,11,1,'ADMISSION','SEED-DEBT',5000,0,0,'演示欠费');
