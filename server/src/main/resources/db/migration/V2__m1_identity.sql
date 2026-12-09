-- ============================================================
-- M1: 真实账号 / 租户门店 / 五角色 / 协议 / 审计
-- 仅包含账号与权限基础数据；密码为演示密码，生产必须重置。
-- ============================================================

CREATE TABLE IF NOT EXISTS `id_agreement` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id` BIGINT UNSIGNED NOT NULL COMMENT '租户ID',
  `version` INT NOT NULL COMMENT '协议版本',
  `title` VARCHAR(120) NOT NULL COMMENT '标题',
  `content` MEDIUMTEXT NOT NULL COMMENT '正文（Markdown/HTML）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '0草稿 1已发布 2停用',
  `published_at` DATETIME(3) DEFAULT NULL COMMENT '发布时间',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `created_by` BIGINT UNSIGNED DEFAULT NULL,
  `updated_by` BIGINT UNSIGNED DEFAULT NULL,
  `deleted_at` DATETIME(3) DEFAULT NULL,
  `version_lock` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '乐观锁（避免与业务version重名）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agreement_version` (`tenant_id`,`version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='员工协议';

CREATE TABLE IF NOT EXISTS `id_agreement_sign` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id` BIGINT UNSIGNED NOT NULL COMMENT '租户ID',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '员工',
  `agreement_id` BIGINT UNSIGNED NOT NULL COMMENT '协议',
  `signed_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '签署时间',
  `ip` VARCHAR(64) DEFAULT NULL COMMENT 'IP',
  `ua` VARCHAR(255) DEFAULT NULL COMMENT 'User-Agent',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `created_by` BIGINT UNSIGNED DEFAULT NULL,
  `updated_by` BIGINT UNSIGNED DEFAULT NULL,
  `deleted_at` DATETIME(3) DEFAULT NULL,
  `version` INT UNSIGNED NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agreement_sign` (`tenant_id`,`user_id`,`agreement_id`),
  KEY `idx_agreement_sign_user` (`tenant_id`,`user_id`,`signed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='员工协议签署';

-- 租户 / 门店
INSERT IGNORE INTO `tn_tenant` (`id`,`name`,`contact_name`,`contact_phone`,`status`,`expire_at`) VALUES
(1,'听花酒馆','曼城','13800000001',1,'2027-12-31');

INSERT IGNORE INTO `tn_store` (`id`,`tenant_id`,`name`,`address`,`status`,`settings_json`) VALUES
(11,1,'听花酒馆（桥南店）','广州市番禺区桥南街',1,JSON_OBJECT('businessDayStart','12:00'));

INSERT IGNORE INTO `tn_store_feature` (`tenant_id`,`store_id`,`feature_key`,`enabled`,`granted_at`,`granted_by`) VALUES
(1,11,'RANK',1,NOW(3),1),
(1,11,'GIFT',1,NOW(3),1),
(1,11,'GROUP_BUY',0,NULL,NULL),
(1,11,'ONLINE_PAY',0,NULL,NULL);

-- 权限点（M1 最小集）
INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(201,'dashboard:view','查看工作台','ADMIN',10),
(202,'store:view','查看门店','ADMIN',20),
(203,'store:create','创建门店','ADMIN',21),
(204,'store:update','编辑门店','ADMIN',22),
(205,'store:status','门店营业状态','ADMIN',23),
(206,'user:view','查看员工','ADMIN',30),
(207,'user:create','新增员工','ADMIN',31),
(208,'user:update','编辑员工','ADMIN',32),
(209,'user:status','停用/启用员工','ADMIN',33),
(210,'user:reset-password','重置员工密码','ADMIN',34),
(211,'role:view','查看角色','ADMIN',40),
(212,'role:update','编辑角色权限','ADMIN',41),
(213,'audit:view','查看操作日志','ADMIN',50),
(214,'player:view','查看玩家','ADMIN',60),
(215,'player:asset:adjust','调整玩家资产','ADMIN',61),
(216,'battle:view','查看比赛','ADMIN',70),
(217,'battle:create','创建比赛','ADMIN',71),
(218,'battle:settle','结算比赛','ADMIN',72),
(219,'battle:void','作废比赛','ADMIN',73),
(220,'order:view','查看订单','ADMIN',80),
(221,'order:refund','退款','ADMIN',81),
(222,'payment:view','查看收款','ADMIN',90),
(223,'finance:view','查看财务','ADMIN',91),
(224,'report:export','导出报表','ADMIN',92),
(225,'system:ping','系统连通性','ADMIN',99);

-- 门店角色（每店独立；store 11 为演示店）
INSERT IGNORE INTO `id_role` (`id`,`tenant_id`,`store_id`,`role_key`,`role_name`,`terminal`,`is_builtin`,`status`) VALUES
(101,1,11,'OWNER','老板','ADMIN',1,1),
(102,1,11,'MANAGER','店长','ADMIN',1,1),
(103,1,11,'DEALER','荷官','DEALER',1,1),
(104,1,11,'CUSTOMER','顾客','CUSTOMER',1,1);

-- 老板：全部
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,101,`permission_key` FROM `id_permission`;
-- 店长：除建店/改角色/导出外
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,102,`permission_key` FROM `id_permission`
WHERE `permission_key` IN ('dashboard:view','store:view','store:update','store:status','user:view','user:create','user:update','user:status','user:reset-password','role:view','audit:view','player:view','player:asset:adjust','battle:view','battle:create','battle:settle','battle:void','order:view','order:refund','payment:view','finance:view');
-- 荷官：现场
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,103,`permission_key` FROM `id_permission`
WHERE `permission_key` IN ('dashboard:view','store:view','player:view','player:asset:adjust','battle:view','battle:create','battle:settle','battle:void','order:view','order:refund','payment:view');

-- 员工账号（密码：admin123 / manager123 / dealer123）
INSERT IGNORE INTO `id_user` (`id`,`tenant_id`,`username`,`password_hash`,`nickname`,`phone`,`status`) VALUES
(1,1,'admin','$2a$10$8/05XLSsOY9yZZiUw9EPTetXfA.Sqb.eOxV9fBg5gd2O58VBusrvi','曼城','13800000001',1),
(2,1,'manager','$2a$10$jsIHNozrn9cfqMNPmnyQAeXtHwFuoT2C3XKJQ7quTsxhg8KSKDpXK','店长小曼','13800000002',1),
(3,1,'dealer','$2a$10$MZfK3Go0BdLfkNLIZED/C.tZIpkp99JXxU6PI69sOrLItXm9opGAy','荷官阿杰','13800000003',1);

INSERT IGNORE INTO `id_membership` (`tenant_id`,`store_id`,`user_id`,`role_id`,`display_name`,`status`) VALUES
(1,11,1,101,'曼城（老板）',1),
(1,11,2,102,'店长小曼',1),
(1,11,3,103,'荷官阿杰',1);

-- 平台账号 / 角色
INSERT IGNORE INTO `pf_user` (`id`,`username`,`password_hash`,`name`,`phone`,`status`,`mfa_secret`) VALUES
(1,'platform','$2a$10$ezpB2a3aurd78d.vuxfpK.WG5Y9cDYgouRwAfk6D35KKqJvMTiXay','平台运营','13900000001',1,'JBSWY3DPEHPK3PXP');

INSERT IGNORE INTO `pf_role` (`id`,`role_key`,`role_name`,`status`) VALUES
(1,'SUPER_ADMIN','平台运营（超级管理员）',1);

INSERT IGNORE INTO `pf_permission` (`permission_key`,`permission_name`) VALUES
('*:*:*','全部权限');

INSERT IGNORE INTO `pf_role_permission` (`role_id`,`permission_key`) VALUES
(1,'*:*:*');

INSERT IGNORE INTO `pf_store` (`tenant_id`,`store_id`,`name`,`status`,`onboarding_status`,`onboarded_by`) VALUES
(1,11,'听花酒馆（桥南店）',1,'DONE',1);

-- 协议（M1）
INSERT IGNORE INTO `id_agreement` (`id`,`tenant_id`,`version`,`title`,`content`,`status`,`published_at`,`version_lock`) VALUES
(1,1,1,'员工合规与保密协议','## 员工合规与保密协议\n\n1. 遵守门店运营规范与赛事规则。\n2. 不得泄露玩家个人信息、资产与经营数据。\n3. 所有结算、退款、资产调整必须按流程留痕。\n4. 违反协议将按公司制度处理。','1',NOW(3),1);

-- 演示顾客（仅账号，玩家档案在 M2 建立）
INSERT IGNORE INTO `id_customer` (`id`,`tenant_id`,`phone`,`nickname`,`status`) VALUES
(1,1,'13800000000','演示顾客',1);

-- 门店座位码/功能等后续 M1 不展开
