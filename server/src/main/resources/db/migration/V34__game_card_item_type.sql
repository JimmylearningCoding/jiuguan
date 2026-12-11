-- 游戏卡从旧的 TICKET 券类型中独立出来；历史套餐组件、比赛模板仍按 itemId 引用。
UPDATE `it_item`
SET `item_type` = 'GAME_CARD',
    `name` = '游戏卡',
    `unit` = '张',
    `description` = 'H5 现场比赛报名/Rebuy/Add-on 使用',
    `updated_at` = NOW(3)
WHERE `tenant_id` = 1 AND `store_id` = 11 AND `id` = 1201
  AND `deleted_at` IS NULL;
