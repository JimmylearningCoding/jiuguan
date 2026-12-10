ALTER TABLE od_order
  ADD COLUMN delivery_battle_id BIGINT UNSIGNED DEFAULT NULL COMMENT '下单时对应的比赛',
  ADD COLUMN delivery_table_id BIGINT UNSIGNED DEFAULT NULL COMMENT '下单时对应的比赛牌桌',
  ADD KEY idx_drink_delivery_table (tenant_id,store_id,delivery_table_id,status);

-- Recover table identity for already placed seat orders whose player still has that seat.
UPDATE od_order o
JOIN bt_battle_player bp ON bp.tenant_id=o.tenant_id AND bp.store_id=o.store_id
  AND bp.player_id=o.player_id AND bp.status=1 AND bp.deleted_at IS NULL
JOIN bt_battle_table t ON t.id=bp.table_id AND t.tenant_id=bp.tenant_id
  AND t.store_id=bp.store_id AND t.battle_id=bp.battle_id AND t.deleted_at IS NULL
JOIN bt_battle b ON b.id=bp.battle_id AND b.tenant_id=bp.tenant_id
  AND b.store_id=bp.store_id AND b.status IN (1,2,3) AND b.deleted_at IS NULL
SET o.delivery_battle_id=bp.battle_id,o.delivery_table_id=bp.table_id
WHERE o.delivery_type='DRINK_CARD' AND o.delivery_table_id IS NULL AND o.deleted_at IS NULL
  AND o.delivery_position=CONCAT(t.table_name,' ',bp.seat_no,'号座')
  AND o.created_at>=b.created_at AND (b.settled_at IS NULL OR o.created_at<=b.settled_at);
