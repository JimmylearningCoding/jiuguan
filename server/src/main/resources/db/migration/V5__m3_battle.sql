-- ============================================================
-- M3: 比赛模板 / 场地 / 比赛作业
-- ============================================================

INSERT IGNORE INTO `bt_room` (`id`,`tenant_id`,`store_id`,`name`,`seat_count`,`status`) VALUES
(1,1,11,'1号桌',9,1),
(2,1,11,'2号桌',9,1),
(3,1,11,'3号桌',6,1);

INSERT IGNORE INTO `bt_booth` (`id`,`tenant_id`,`store_id`,`name`,`sort`,`status`) VALUES
(1,1,11,'A1卡座',10,1),
(2,1,11,'A2卡座',20,1);

INSERT IGNORE INTO `bt_seat_qrcode` (`tenant_id`,`store_id`,`room_id`,`seat_no`,`env`,`qr_url`) VALUES
(1,11,1,1,'local','https://dlr.example.com/seat?roomId=1&seat=1'),
(1,11,1,2,'local','https://dlr.example.com/seat?roomId=1&seat=2'),
(1,11,2,1,'local','https://dlr.example.com/seat?roomId=2&seat=1');

INSERT IGNORE INTO `bt_template` (`id`,`tenant_id`,`store_id`,`name`,`code`,`battle_type`,`table_mode`,`status`,`template_version`,`config_json`) VALUES
(1,1,11,'听雨赛','TINGYU','LEAGUE','SINGLE',1,1,
 JSON_OBJECT('ticketItemId',1001,'ticketQty',1,'rebuyItemId',1001,'rebuyQty',1,'rebuyLimit',3,'rebuyIntervalMinutes',0,'allowDebt',false,'startingChips',10000,
   'rankRewards',JSON_ARRAY(JSON_OBJECT('rank',1,'itemId',1001,'qty',3),JSON_OBJECT('rank',2,'itemId',1001,'qty',2)))),
(2,1,11,'听花赛','TINGHUA','LEAGUE','SINGLE',1,1,
 JSON_OBJECT('ticketItemId',1002,'ticketQty',1,'rebuyItemId',1002,'rebuyQty',1,'rebuyLimit',5,'rebuyIntervalMinutes',0,'allowDebt',true,'startingChips',20000,
   'rankRewards',JSON_ARRAY(JSON_OBJECT('rank',1,'itemId',1003,'qty',1000),JSON_OBJECT('rank',2,'itemId',1001,'qty',2)))),
(3,1,11,'超级一命通关','ONE_LIFE','ENTERTAINMENT','SINGLE',1,1,
 JSON_OBJECT('ticketItemId',1001,'ticketQty',1,'rebuyItemId',NULL,'rebuyQty',0,'rebuyLimit',0,'rebuyIntervalMinutes',0,'allowDebt',false,'startingChips',5000,
   'rankRewards',JSON_ARRAY(JSON_OBJECT('rank',1,'itemId',1001,'qty',2))));

INSERT IGNORE INTO `bt_template_version` (`tenant_id`,`store_id`,`template_id`,`template_version`,`snapshot_json`)
SELECT `tenant_id`,`store_id`,`id`,`template_version`,`config_json` FROM `bt_template` WHERE `id` IN (1,2,3);

ALTER TABLE `bt_battle_action` ADD COLUMN `idempotency_key` VARCHAR(80) NULL COMMENT '幂等键' AFTER `operator_id`;
ALTER TABLE `bt_battle_action` ADD UNIQUE KEY `uk_battle_action_idem` (`idempotency_key`);
