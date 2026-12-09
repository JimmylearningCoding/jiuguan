-- 门店角色同一角色在两端的权限不同：管理后台菜单 + 荷官端功能。
-- 对齐线上：老板/店长/吧台/发牌员 四个门店角色。
UPDATE `id_role` SET `role_name`='发牌员' WHERE `tenant_id`=1 AND `store_id`=11 AND `role_key`='DEALER';

INSERT INTO `id_role` (`tenant_id`,`store_id`,`role_key`,`role_name`,`terminal`,`is_builtin`,`status`)
SELECT 1,11,'BAR','吧台','ADMIN',1,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `id_role` WHERE `tenant_id`=1 AND `store_id`=11 AND `role_key`='BAR');

-- 管理后台权限：吧台
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,p.`permission_key`
FROM `id_role` r CROSS JOIN `id_permission` p
WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='BAR' AND p.`terminal`='ADMIN'
  AND p.`permission_key` IN ('dashboard:view','player:view','order:view','catalog:view','catalog:update','finance:view');

-- 管理后台权限：发牌员
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,p.`permission_key`
FROM `id_role` r CROSS JOIN `id_permission` p
WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='DEALER' AND p.`terminal`='ADMIN'
  AND p.`permission_key` IN ('dashboard:view','player:view','player:update','battle:view','battle:create','battle:settle','order:view','catalog:view','file:upload');

-- 荷官端权限：老板 9001-9006
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,p.`permission_key`
FROM `id_role` r CROSS JOIN `id_permission` p
WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='OWNER' AND p.`terminal`='DEALER'
  AND p.`permission_key` IN ('dealer:battle','dealer:drink','dealer:player','dealer:operation','dealer:worklog','dealer:switch-store');

-- 荷官端权限：店长 9001-9005
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,p.`permission_key`
FROM `id_role` r CROSS JOIN `id_permission` p
WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='MANAGER' AND p.`terminal`='DEALER'
  AND p.`permission_key` IN ('dealer:battle','dealer:drink','dealer:player','dealer:operation','dealer:worklog');

-- 荷官端权限：吧台 9002/9005
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,p.`permission_key`
FROM `id_role` r CROSS JOIN `id_permission` p
WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='BAR' AND p.`terminal`='DEALER'
  AND p.`permission_key` IN ('dealer:drink','dealer:worklog');
