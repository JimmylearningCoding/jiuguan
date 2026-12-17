-- 记录吧台订单经手人（员工）。历史已完成订单从 ORDER_DELIVER 审计中回填。
ALTER TABLE `od_order`
  ADD COLUMN `handler_id` BIGINT UNSIGNED NULL COMMENT '经手人（员工ID）' AFTER `operator_id`;

UPDATE `od_order` o
SET o.handler_id = (
  SELECT a.user_id
  FROM `sys_audit_log` a
  WHERE a.target_type='ORDER' AND a.action='ORDER_DELIVER'
    AND a.target_id=o.id AND a.deleted_at IS NULL
  ORDER BY a.id DESC
  LIMIT 1
)
WHERE o.handler_id IS NULL;
