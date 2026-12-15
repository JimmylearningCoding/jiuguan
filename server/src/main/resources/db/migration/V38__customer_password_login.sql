-- Customer password login. Existing customers keep NULL until they set a password.
ALTER TABLE `id_customer`
  ADD COLUMN `password_hash` VARCHAR(255) NULL COMMENT '顾客登录密码哈希' AFTER `avatar_url`;

-- Only owner/manager in the admin terminal may reset customer login passwords.
INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(260,'customer:password:reset','重置顾客登录密码','ADMIN',64);

INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,101,'customer:password:reset'),
(1,11,102,'customer:password:reset');
