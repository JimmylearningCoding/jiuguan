-- 多租户品牌展示文案。
ALTER TABLE `tn_tenant`
  ADD COLUMN `brand_name` VARCHAR(80) NULL COMMENT '品牌展示名（登录页/前端标题等）' AFTER `name`;

UPDATE `tn_tenant` SET `brand_name` = `name` WHERE `brand_name` IS NULL;
UPDATE `tn_tenant` SET `brand_name` = 'STARRIVER' WHERE `code` = 'starriver';
UPDATE `tn_tenant` SET `brand_name` = '博德酒馆' WHERE `code` = 'bode';
