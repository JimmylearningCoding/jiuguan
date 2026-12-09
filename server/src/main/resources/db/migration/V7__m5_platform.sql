-- ============================================================
-- M5: 平台运营端（套餐/订阅/账单/授权/模板/开店向导）
-- ============================================================

ALTER TABLE `pf_onboarding` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '开店提交幂等键' AFTER `payload_json`;
ALTER TABLE `pf_onboarding` ADD UNIQUE KEY `uk_onboarding_idem` (`idempotency_key`);

INSERT IGNORE INTO `pf_plan` (`id`,`name`,`store_limit`,`staff_limit`,`price_cent`,`features_json`,`status`) VALUES
(1,'基础版',1,20,29900,JSON_ARRAY('RANK','GIFT'),1),
(2,'标准版',5,100,99900,JSON_ARRAY('RANK','GIFT','GROUP_BUY'),1),
(3,'旗舰版',20,500,299900,JSON_ARRAY('RANK','GIFT','GROUP_BUY','ONLINE_PAY'),1);

INSERT IGNORE INTO `pf_subscription` (`id`,`tenant_id`,`plan_id`,`start_at`,`end_at`,`status`) VALUES
(1,1,2,'2026-01-01','2027-12-31',1);

INSERT IGNORE INTO `pf_billing` (`id`,`tenant_id`,`period`,`amount_cent`,`status`,`method`) VALUES
(1,1,'2026-12',99900,0,NULL);

INSERT IGNORE INTO `pf_feature_grant` (`tenant_id`,`store_id`,`feature_key`,`enabled`,`granted_by`) VALUES
(1,11,'RANK',1,1),
(1,11,'GIFT',1,1),
(1,11,'GROUP_BUY',0,1),
(1,11,'ONLINE_PAY',0,1);

INSERT IGNORE INTO `pf_template` (`id`,`type`,`name`,`template_version`,`payload_json`,`status`) VALUES
(1,'ITEM','基础商品模板',1,JSON_OBJECT('items',JSON_ARRAY(JSON_OBJECT('name','矿泉水','type','PRODUCT','priceCent',500))),1),
(2,'BATTLE','听雨赛模板',1,JSON_OBJECT('battleType','LEAGUE','ticketItemId',1001,'rebuyLimit',3),1),
(3,'RANK','段位模板',1,JSON_OBJECT('tiers',JSON_ARRAY('黑铁','青铜','白银','黄金')),1),
(4,'ROLE','门店角色模板',1,JSON_OBJECT('roles',JSON_ARRAY('OWNER','MANAGER','DEALER','CUSTOMER')),1);

INSERT IGNORE INTO `pf_onboarding` (`id`,`tenant_id`,`store_id`,`step`,`status`,`operator_id`,`payload_json`,`idempotency_key`) VALUES
(1,1,11,6,'DONE',1,JSON_OBJECT('seed',true),'seed-onboarding');
