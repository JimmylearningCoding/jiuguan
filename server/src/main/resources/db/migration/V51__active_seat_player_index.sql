CREATE INDEX idx_battle_player_seated
    ON bt_battle_player (tenant_id, store_id, player_id, status);
