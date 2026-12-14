ALTER TABLE bt_mtt_move_plan DROP INDEX uk_mtt_move_player;
CREATE INDEX idx_mtt_move_player ON bt_mtt_move_plan (tenant_id,store_id,battle_id,player_id,status);
