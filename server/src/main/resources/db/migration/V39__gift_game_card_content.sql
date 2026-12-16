-- 礼包内容统一为游戏卡 / 酒卡 / 实物奖励。
-- 旧 TICKET 礼包内容改为本店游戏卡，保留原数量与有效天数。
UPDATE `mk_gift_content` c
JOIN (
    SELECT tenant_id, store_id, MIN(id) AS game_card_id
    FROM `it_item`
    WHERE item_type = 'GAME_CARD' AND deleted_at IS NULL
    GROUP BY tenant_id, store_id
) g ON g.tenant_id = c.tenant_id AND g.store_id = c.store_id
SET c.reward_type = 'GAME_CARD',
    c.reward_item_id = g.game_card_id,
    c.updated_at = NOW(3)
WHERE c.reward_type = 'TICKET'
  AND c.deleted_at IS NULL;

-- 历史礼包简介仍写着“精酿券”，统一改为游戏卡，避免与实际礼包内容不一致。
UPDATE `mk_gift`
SET `description` = REPLACE(`description`, '精酿券', '游戏卡'),
    `updated_at` = NOW(3)
WHERE `deleted_at` IS NULL
  AND `description` LIKE '%精酿券%';
