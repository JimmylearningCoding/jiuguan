-- 租户登录码：门店名称可改，登录码稳定。
ALTER TABLE `tn_tenant` ADD COLUMN `code` VARCHAR(40) NULL COMMENT '租户登录码' AFTER `name`;
UPDATE `tn_tenant` SET `code`='somtop' WHERE `id`=1;
ALTER TABLE `tn_tenant` MODIFY COLUMN `code` VARCHAR(40) NOT NULL COMMENT '租户登录码';
CREATE UNIQUE INDEX `uk_tenant_code` ON `tn_tenant` (`code`);
