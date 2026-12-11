-- Bring the three original demo templates into the H5 game-card registration flow.
-- Existing battle snapshots are intentionally unchanged; new battles use the new template version.
UPDATE bt_template t
SET t.config_json = JSON_SET(
        t.config_json,
        '$.gameCard', JSON_OBJECT(
            'itemId', 1201,
            'entryQty', GREATEST(1, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.ticketQty')) AS UNSIGNED), 1)),
            'rebuyQty', COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.rebuyQty')) AS UNSIGNED), 0),
            'addOnQty', 0),
        '$.chipConfig', JSON_OBJECT(
            'name', '标准筹码',
            'initial', GREATEST(1, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.startingChips')) AS UNSIGNED), 20000)),
            'rebuyChips', GREATEST(1, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.startingChips')) AS UNSIGNED), 20000)),
            'addOnChips', GREATEST(1, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.startingChips')) AS UNSIGNED), 20000))),
        '$.liveEventRules', JSON_OBJECT(
            'rebuyLimit', COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(t.config_json, '$.rebuyLimit')) AS UNSIGNED), 0),
            'addOnLimit', 0,
            'rebuyCutoffMinutes', 0,
            'addOnCutoffMinutes', 0,
            'rebuyCutoffLevel', 0,
            'addOnCutoffLevel', 0,
            'rebuyCutoffReminderEnabled', FALSE))
    , t.template_version = t.template_version + 1
WHERE t.tenant_id = 1 AND t.store_id = 11 AND t.id IN (1, 2, 3)
  AND t.code IN ('TINGYU', 'TINGHUA', 'ONE_LIFE')
  AND t.deleted_at IS NULL
  AND JSON_EXTRACT(t.config_json, '$.gameCard') IS NULL
  AND EXISTS (SELECT 1 FROM it_item i WHERE i.id = 1201 AND i.tenant_id = t.tenant_id
              AND i.store_id = t.store_id AND i.item_type = 'TICKET' AND i.deleted_at IS NULL);

INSERT INTO bt_template_version (tenant_id, store_id, template_id, template_version, snapshot_json)
SELECT t.tenant_id, t.store_id, t.id, t.template_version, t.config_json
FROM bt_template t
WHERE t.tenant_id = 1 AND t.store_id = 11 AND t.id IN (1, 2, 3)
  AND t.code IN ('TINGYU', 'TINGHUA', 'ONE_LIFE')
  AND JSON_EXTRACT(t.config_json, '$.gameCard.itemId') IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM bt_template_version v WHERE v.tenant_id = t.tenant_id AND v.store_id = t.store_id
      AND v.template_id = t.id AND v.template_version = t.template_version AND v.deleted_at IS NULL);
