CREATE TABLE IF NOT EXISTS bt_mtt_move_plan (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT UNSIGNED NOT NULL,
  store_id BIGINT UNSIGNED NOT NULL,
  battle_id BIGINT UNSIGNED NOT NULL,
  player_id BIGINT UNSIGNED NOT NULL,
  from_table_id BIGINT UNSIGNED NOT NULL,
  from_seat_no INT NOT NULL,
  to_table_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  completed_at DATETIME(3) DEFAULT NULL,
  UNIQUE KEY uk_mtt_move_player (tenant_id,store_id,battle_id,player_id),
  KEY idx_mtt_move_target (tenant_id,store_id,battle_id,to_table_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
