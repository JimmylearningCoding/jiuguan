-- ============================================================
-- M8: 礼包/核销、段位周月榜、财务对账、图片上传
-- ============================================================

ALTER TABLE `mk_gift_voucher` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '发放幂等键' AFTER `content_snapshot_json`;
ALTER TABLE `mk_gift_voucher` ADD UNIQUE KEY `uk_gift_voucher_idem` (`idempotency_key`);

ALTER TABLE `mk_gift_redeem` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '核销幂等键' AFTER `redeemed_at`;
ALTER TABLE `mk_gift_redeem` ADD UNIQUE KEY `uk_gift_redeem_idem` (`idempotency_key`);

CREATE TABLE IF NOT EXISTS `fn_daily_close` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id` BIGINT UNSIGNED NOT NULL COMMENT '租户ID',
  `store_id` BIGINT UNSIGNED NOT NULL COMMENT '门店ID',
  `biz_date` DATE NOT NULL COMMENT '营业日',
  `gross_cent` BIGINT NOT NULL DEFAULT 0 COMMENT '收款总额',
  `refund_cent` BIGINT NOT NULL DEFAULT 0 COMMENT '退款总额',
  `net_cent` BIGINT NOT NULL DEFAULT 0 COMMENT '净额',
  `order_count` INT NOT NULL DEFAULT 0 COMMENT '订单数',
  `payment_count` INT NOT NULL DEFAULT 0 COMMENT '收款笔数',
  `refund_count` INT NOT NULL DEFAULT 0 COMMENT '退款笔数',
  `methods_json` JSON DEFAULT NULL COMMENT '按方式汇总',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1已结账',
  `closed_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '结账人',
  `closed_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '结账时间',
  `remark` VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `created_by` BIGINT UNSIGNED DEFAULT NULL,
  `updated_by` BIGINT UNSIGNED DEFAULT NULL,
  `deleted_at` DATETIME(3) DEFAULT NULL,
  `version` INT UNSIGNED NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_daily_close` (`tenant_id`,`store_id`,`biz_date`),
  KEY `idx_daily_close_date` (`tenant_id`,`store_id`,`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='日结账单';

INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(237,'gift:view','查看礼包','ADMIN',100),
(238,'gift:create','维护礼包','ADMIN',101),
(239,'gift:issue','发放礼包','ADMIN',102),
(240,'gift:redeem','核销礼包','DEALER',103),
(241,'rank:view','查看榜单/段位','ADMIN',104),
(242,'finance:reconcile','财务日结','ADMIN',105),
(243,'file:upload','上传图片','ADMIN',106);

-- 老板：新增全部
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,101,`permission_key` FROM `id_permission` WHERE `id` BETWEEN 237 AND 243;
-- 店长
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,102,'gift:view'),(1,11,102,'gift:create'),(1,11,102,'gift:issue'),(1,11,102,'gift:redeem'),
(1,11,102,'rank:view'),(1,11,102,'finance:reconcile'),(1,11,102,'file:upload');
-- 荷官
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,103,'gift:view'),(1,11,103,'gift:redeem'),(1,11,103,'rank:view');

INSERT IGNORE INTO `mk_gift` (`id`,`tenant_id`,`store_id`,`name`,`category`,`description`,`unit`,`status`) VALUES
(1,1,11,'新人礼包','GENERAL','到店新人礼：精酿券 1 张 + 500 Units 酒卡','份',1),
(2,1,11,'冠军礼包','MATCH','比赛冠军礼：精酿券 3 张 + 1000 Units 酒卡','份',1);

INSERT IGNORE INTO `mk_gift_content` (`id`,`tenant_id`,`store_id`,`gift_id`,`reward_type`,`reward_item_id`,`quantity`,`expire_days`) VALUES
(1,1,11,1,'TICKET',1001,1,30),
(2,1,11,1,'DRINK_CARD',1003,500,30),
(3,1,11,2,'TICKET',1001,3,30),
(4,1,11,2,'DRINK_CARD',1003,1000,30);

INSERT IGNORE INTO `mk_gift_voucher` (`id`,`tenant_id`,`store_id`,`player_id`,`gift_id`,`code`,`status`,`expire_at`,`source_biz_id`,`content_snapshot_json`) VALUES
(1,1,11,1,1,'GIFT-DEMO-001',0,'2027-12-31 23:59:59','SEED',JSON_ARRAY(JSON_OBJECT('rewardType','TICKET','rewardItemId',1001,'quantity',1,'expireDays',30),JSON_OBJECT('rewardType','DRINK_CARD','rewardItemId',1003,'quantity',500,'expireDays',30))),
(2,1,11,1,2,'GIFT-DEMO-002',0,'2027-12-31 23:59:59','SEED',JSON_ARRAY(JSON_OBJECT('rewardType','TICKET','rewardItemId',1001,'quantity',3,'expireDays',30),JSON_OBJECT('rewardType','DRINK_CARD','rewardItemId',1003,'quantity',1000,'expireDays',30)));

INSERT IGNORE INTO `as_item_log` (`tenant_id`,`store_id`,`player_id`,`item_id`,`change_qty`,`biz_type`,`biz_id`,`remark`,`idempotency_key`) VALUES
(1,11,1,1003,500,'ADJUST','M8-SEED','M8周榜种子','M8-SEED-1'),
(1,11,2,1003,2000,'ADJUST','M8-SEED','M8周榜种子','M8-SEED-2'),
(1,11,3,1003,3000,'ADJUST','M8-SEED','M8周榜种子','M8-SEED-3');
