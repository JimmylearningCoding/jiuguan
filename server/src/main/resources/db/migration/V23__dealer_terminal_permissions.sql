-- 区分门店经营角色与平台/研发超级管理员，并补齐荷官端权限。
-- 平台超级管理员不再属于门店角色列表，也不是“老板本人”。
UPDATE `id_role`
SET `role_name`='平台超级管理员'
WHERE `tenant_id`=1 AND `store_id`=11 AND `role_key`='SUPER_ADMIN';

UPDATE `id_membership`
SET `display_name`='hzmm（平台超级管理员）'
WHERE `tenant_id`=1 AND `store_id`=11 AND `user_id`=(SELECT `id` FROM `id_user` WHERE `tenant_id`=1 AND `username`='hzmm' LIMIT 1);

INSERT INTO `id_permission` (`permission_key`,`permission_name`,`terminal`,`parent_key`,`sort`)
VALUES
('dealer:battle','比赛管理','DEALER',NULL,9001),
('dealer:drink','酒水管理','DEALER',NULL,9002),
('dealer:player','玩家管理','DEALER',NULL,9003),
('dealer:operation','经营数据','DEALER',NULL,9004),
('dealer:worklog','工时','DEALER',NULL,9005),
('dealer:switch-store','换店','DEALER',NULL,9006),
('dealer:gift-redeem','礼包商品核销','DEALER',NULL,9007),
('dealer:gift-query','礼包商品查询','DEALER',NULL,9008),
('dealer:bonus-adjust','赠金调整','DEALER',NULL,9009)
ON DUPLICATE KEY UPDATE
`permission_name`=VALUES(`permission_name`),
`terminal`=VALUES(`terminal`),
`sort`=VALUES(`sort`);

-- 发牌员默认拥有：比赛管理、工时（与线上 9001/9005 对齐）
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,'dealer:battle'
FROM `id_role` r WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='DEALER';
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.`tenant_id`,r.`store_id`,r.`id`,'dealer:worklog'
FROM `id_role` r WHERE r.`tenant_id`=1 AND r.`store_id`=11 AND r.`role_key`='DEALER';
