-- STAR RIVER 品牌切换：租户登录码从 somtop 切换到 starriver。
UPDATE `tn_tenant`
SET `code` = 'starriver'
WHERE `id` = 1 AND `code` = 'somtop';
