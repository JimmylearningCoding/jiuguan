-- 修复 V12 在已存在 smoke 数据时的显式主键冲突；按业务唯一键创建。
INSERT INTO `id_role` (`tenant_id`,`store_id`,`role_key`,`role_name`,`terminal`,`is_builtin`,`status`)
SELECT 1,11,'SUPER_ADMIN','超级管理员（老板本人）','ADMIN',1,1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `id_role` WHERE tenant_id=1 AND store_id=11 AND role_key='SUPER_ADMIN');

SET @rid := (SELECT id FROM `id_role` WHERE tenant_id=1 AND store_id=11 AND role_key='SUPER_ADMIN' LIMIT 1);

INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,@rid,`permission_key` FROM `id_permission`;
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,@rid,'*:*:*');

INSERT INTO `id_user` (`tenant_id`,`username`,`password_hash`,`nickname`,`phone`,`status`)
SELECT 1,'hzmm','$2y$10$Xlb51Z/AmZhZAIrRAuO.yOIto.DusXY4KQmyIRgLRq9CFPbnR67SO','hzmm（超级管理员）','13900000009',1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `id_user` WHERE tenant_id=1 AND username='hzmm');

SET @uid := (SELECT id FROM `id_user` WHERE tenant_id=1 AND username='hzmm' LIMIT 1);

INSERT INTO `id_membership` (`tenant_id`,`store_id`,`user_id`,`role_id`,`display_name`,`status`)
SELECT 1,11,@uid,@rid,'hzmm（超级管理员）',1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `id_membership` WHERE tenant_id=1 AND store_id=11 AND user_id=@uid);

-- 平台账号按 username 幂等
INSERT INTO `pf_user` (`username`,`password_hash`,`name`,`phone`,`status`,`mfa_secret`)
SELECT 'hzmm','$2y$10$Xlb51Z/AmZhZAIrRAuO.yOIto.DusXY4KQmyIRgLRq9CFPbnR67SO','hzmm 超级管理员','13900000009',1,'JBSWY3DPEHPK3PXP' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `pf_user` WHERE username='hzmm');
