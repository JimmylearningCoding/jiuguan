-- 清理 M8/M9 的三个旧预置礼包。只匹配预置 ID 与门店归属，不按名称处理。
-- 已发放、已核销或被比赛模板引用的礼包保留历史并停用；其余软删除。
UPDATE mk_gift
SET status=0,updated_at=NOW(3)
WHERE tenant_id=1 AND store_id=11 AND id IN (1,2,3) AND deleted_at IS NULL;

UPDATE mk_gift g
SET status=0,deleted_at=NOW(3),updated_at=NOW(3)
WHERE g.tenant_id=1 AND g.store_id=11 AND g.id IN (1,2,3) AND g.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM mk_gift_voucher v
    WHERE v.tenant_id=g.tenant_id AND v.store_id=g.store_id AND v.gift_id=g.id
  )
  AND NOT EXISTS (
    SELECT 1 FROM bt_template t
    JOIN JSON_TABLE(t.config_json,'$.rewardsByRank[*]' COLUMNS(gift_id BIGINT PATH '$.giftId')) j
    WHERE t.tenant_id=g.tenant_id AND t.store_id=g.store_id AND t.deleted_at IS NULL AND j.gift_id=g.id
  )
  AND NOT EXISTS (
    SELECT 1 FROM bt_template_version tv
    JOIN JSON_TABLE(tv.snapshot_json,'$.config.rewardsByRank[*]' COLUMNS(gift_id BIGINT PATH '$.giftId')) j
    WHERE tv.tenant_id=g.tenant_id AND tv.store_id=g.store_id AND tv.deleted_at IS NULL AND j.gift_id=g.id
  );

UPDATE mk_gift_content c
JOIN mk_gift g ON g.id=c.gift_id AND g.tenant_id=c.tenant_id AND g.store_id=c.store_id
SET c.deleted_at=COALESCE(c.deleted_at,NOW(3)),c.updated_at=NOW(3)
WHERE g.tenant_id=1 AND g.store_id=11 AND g.id IN (1,2,3) AND g.deleted_at IS NOT NULL;
