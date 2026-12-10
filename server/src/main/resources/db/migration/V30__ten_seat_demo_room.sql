-- 演示一张 10 人桌，用于验证顾客端 10 座桌位布局。
INSERT INTO `bt_room` (`table_no`,`tenant_id`,`store_id`,`name`,`seat_count`,`status`)
SELECT COALESCE(MAX(`table_no`), 0) + 1, 1, 11, '4号桌', 10, 1
FROM `bt_room`
WHERE NOT EXISTS (
  SELECT 1 FROM `bt_room` r2
  WHERE r2.`tenant_id`=1 AND r2.`store_id`=11 AND r2.`name`='4号桌' AND r2.`deleted_at` IS NULL
);
