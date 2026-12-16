-- 老板、店长及以上角色可调整游戏卡/酒卡有效期。
INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(261,'player:asset:expiry','调整游戏卡/酒卡有效期','ADMIN',62);

INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT r.tenant_id, r.store_id, r.id, 'player:asset:expiry'
FROM `id_role` r
WHERE r.deleted_at IS NULL
  AND r.role_key IN ('OWNER','MANAGER','SUPER_ADMIN');
