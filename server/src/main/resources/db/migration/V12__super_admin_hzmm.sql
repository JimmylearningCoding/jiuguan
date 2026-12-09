-- 超级管理员账号 hzmm / 34341234
-- 1) 门店后台：SUPER_ADMIN 角色，拥有 *:*:* 全权限
INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(250,'*:*:*','全部权限（超级管理员）','ADMIN',999);

INSERT IGNORE INTO `id_role` (`id`,`tenant_id`,`store_id`,`role_key`,`role_name`,`terminal`,`is_builtin`,`status`) VALUES
(105,1,11,'SUPER_ADMIN','超级管理员（老板本人）','ADMIN',1,1);

INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,105,`permission_key` FROM `id_permission`;
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,105,'*:*:*');

-- 2) 门店员工账号
INSERT IGNORE INTO `id_user` (`id`,`tenant_id`,`username`,`password_hash`,`nickname`,`phone`,`status`) VALUES
(4,1,'hzmm','$2y$10$Xlb51Z/AmZhZAIrRAuO.yOIto.DusXY4KQmyIRgLRq9CFPbnR67SO','hzmm（超级管理员）','13900000009',1);

INSERT IGNORE INTO `id_membership` (`id`,`tenant_id`,`store_id`,`user_id`,`role_id`,`display_name`,`status`) VALUES
(4,1,11,4,105,'hzmm（超级管理员）',1);

-- 3) 平台运营：同账号也可进入平台端（MFA 本地 123456）
INSERT IGNORE INTO `pf_user` (`id`,`username`,`password_hash`,`name`,`phone`,`status`,`mfa_secret`) VALUES
(2,'hzmm','$2y$10$Xlb51Z/AmZhZAIrRAuO.yOIto.DusXY4KQmyIRgLRq9CFPbnR67SO','hzmm 超级管理员','13900000009',1,'JBSWY3DPEHPK3PXP');
