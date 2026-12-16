-- STAR RIVER 品牌切换：租户展示名与门店名称。
UPDATE `tn_tenant`
SET `name` = 'STARRIVER'
WHERE `id` = 1 AND `code` = 'somtop';

UPDATE `tn_store`
SET `name` = '星河酒馆'
WHERE `id` = 11 AND `tenant_id` = 1;
