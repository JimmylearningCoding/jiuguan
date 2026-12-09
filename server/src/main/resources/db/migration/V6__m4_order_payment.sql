-- ============================================================
-- M4: 订单 / 线下收款 / 退款 / 对账
-- ============================================================

ALTER TABLE `od_order` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '创建幂等键' AFTER `remark`;
ALTER TABLE `od_order` ADD UNIQUE KEY `uk_order_idem` (`idempotency_key`);

ALTER TABLE `pm_refund` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '退款幂等键' AFTER `reason`;
ALTER TABLE `pm_refund` ADD UNIQUE KEY `uk_refund_idem` (`idempotency_key`);

INSERT IGNORE INTO `id_permission` (`id`,`permission_key`,`permission_name`,`terminal`,`sort`) VALUES
(232,'order:create','创建订单','ADMIN',82),
(233,'order:deliver','订单交付','ADMIN',83),
(234,'order:cancel','取消订单','ADMIN',84),
(235,'payment:create','登记收款','ADMIN',85),
(236,'payment:refund','退款登记','ADMIN',86);

INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`)
SELECT 1,11,101,`permission_key` FROM `id_permission` WHERE `permission_key` IN
('order:create','order:deliver','order:cancel','payment:create','payment:refund');
INSERT IGNORE INTO `id_role_permission` (`tenant_id`,`store_id`,`role_id`,`permission_key`) VALUES
(1,11,102,'order:create'),(1,11,102,'order:deliver'),(1,11,102,'order:cancel'),(1,11,102,'payment:create'),(1,11,102,'payment:refund'),
(1,11,103,'order:create'),(1,11,103,'order:deliver'),(1,11,103,'order:cancel'),(1,11,103,'payment:create'),(1,11,103,'payment:refund');
