-- H5 default demo seed: a usable game card, a POS package containing both card types,
-- and a ready-to-create SNG template. Existing historical templates/packages are left untouched.
INSERT INTO `it_item` (`id`,`tenant_id`,`store_id`,`item_type`,`name`,`unit`,`description`,`sell_status`,`is_core`)
VALUES (1201,1,11,'TICKET','游戏卡','张','H5 现场比赛报名/Rebuy/Add-on 使用',1,0)
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`),`description`=VALUES(`description`),`sell_status`=1,`deleted_at`=NULL;

INSERT INTO `it_item` (`id`,`tenant_id`,`store_id`,`item_type`,`name`,`unit`,`description`,`sell_status`,`is_core`)
VALUES (1202,1,11,'PACKAGE','198元体验套餐','份','游戏卡 5 张 + 酒卡 2 张，POS 收款后由荷官确认入账',1,0)
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`),`description`=VALUES(`description`),`sell_status`=1,`deleted_at`=NULL;

INSERT INTO `it_sku` (`id`,`tenant_id`,`store_id`,`item_id`,`sku_code`,`specs_json`,`cash_price_cent`,`units_price`,`drink_card_item_id`)
VALUES (2202,1,11,1202,'H5-PKG-198',NULL,19800,NULL,NULL)
ON DUPLICATE KEY UPDATE `cash_price_cent`=VALUES(`cash_price_cent`),`units_price`=NULL,`deleted_at`=NULL;

INSERT INTO `it_component` (`id`,`tenant_id`,`store_id`,`package_item_id`,`comp_item_id`,`comp_type`,`quantity`,`expire_days`)
VALUES (3201,1,11,1202,1201,'GAME_CARD',5,NULL)
ON DUPLICATE KEY UPDATE `quantity`=5,`deleted_at`=NULL;
INSERT INTO `it_component` (`id`,`tenant_id`,`store_id`,`package_item_id`,`comp_item_id`,`comp_type`,`quantity`,`expire_days`)
VALUES (3202,1,11,1202,1003,'DRINK_CARD',2,NULL)
ON DUPLICATE KEY UPDATE `quantity`=2,`deleted_at`=NULL;

INSERT INTO `bt_template` (`id`,`tenant_id`,`store_id`,`name`,`code`,`battle_type`,`table_mode`,`status`,`template_version`,`config_json`)
VALUES (4,1,11,'H5 体验赛','H5_SNG','SNG','SINGLE',1,1,
'{"gameCard":{"itemId":1201,"entryQty":1,"rebuyQty":1,"addOnQty":1},"chipConfig":{"name":"标准筹码","initial":20000,"rebuyChips":20000,"addOnChips":20000,"rebuyTiers":[],"rebuyTip":""},"liveEventRules":{"rebuyLimit":0,"addOnLimit":0,"rebuyCutoffMinutes":0,"addOnCutoffMinutes":0},"entryTicket":{"displayItemId":1201,"displayCount":1,"deductOrder":[]},"rankRewards":[{"rank":1,"itemId":1003,"qty":1}],"rebuyOptions":[],"rewardsByRank":[]}')
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`),`battle_type`=VALUES(`battle_type`),`table_mode`=VALUES(`table_mode`),`status`=1,`config_json`=VALUES(`config_json`),`deleted_at`=NULL;
