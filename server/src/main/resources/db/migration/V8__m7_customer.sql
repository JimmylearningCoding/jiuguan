-- ============================================================
-- M7: 顾客端 H5（首页/桌况/榜单/段位/我的）
-- ============================================================

INSERT IGNORE INTO `as_player` (`id`,`tenant_id`,`store_id`,`sid`,`name`,`phone`,`status`,`special_score`) VALUES
(2,1,11,'1005205','陈柏宇','13800000005',1,0),
(3,1,11,'1005206','超','13800000006',1,0),
(4,1,11,'1005207','小曼','13800000007',1,0);

INSERT IGNORE INTO `as_wallet` (`tenant_id`,`store_id`,`player_id`,`principal_cent`,`bonus_cent`,`frozen_cent`) VALUES
(1,11,2,0,0,0),(1,11,3,0,0,0),(1,11,4,0,0,0);

INSERT IGNORE INTO `as_item_batch` (`tenant_id`,`store_id`,`player_id`,`item_id`,`quantity`,`remaining`,`batch_no`) VALUES
(1,11,2,1003,2000,2000,'SEED-CARD-2'),
(1,11,3,1003,3000,3000,'M7-CARD-3'),
(1,11,4,1003,500,500,'M7-CARD-4');

INSERT IGNORE INTO `rk_season` (`id`,`tenant_id`,`store_id`,`name`,`start_at`,`end_at`,`status`,`inherit_ratio`) VALUES
(1,1,11,'S1 赛季','2026-12-01 12:00:00','2027-03-01 12:00:00',1,30);

INSERT IGNORE INTO `rk_tier` (`id`,`tenant_id`,`store_id`,`season_id`,`name`,`min_score`,`rebuy_chips`) VALUES
(1,1,11,1,'坚韧黑铁',-9999,0),
(2,1,11,1,'英勇青铜',0,1000),
(3,1,11,1,'不屈白银',10,2000),
(4,1,11,1,'荣耀黄金',20,3000),
(5,1,11,1,'华贵铂金',30,5000),
(6,1,11,1,'璀璨钻石',40,8000);

INSERT IGNORE INTO `rk_tier_reward` (`tenant_id`,`store_id`,`tier_id`,`reward_type`,`item_id`,`quantity`,`expire_days`) VALUES
(1,11,3,'TICKET',1001,1,30),
(1,11,4,'TICKET',1001,2,30),
(1,11,5,'DRINK_CARD',1003,500,30);

INSERT IGNORE INTO `as_points_account` (`id`,`tenant_id`,`store_id`,`player_id`,`season_id`,`score`) VALUES
(1,1,11,1,1,42),
(2,1,11,2,1,-3),
(3,1,11,3,1,-8),
(4,1,11,4,1,-10);

INSERT IGNORE INTO `rk_score_log` (`tenant_id`,`store_id`,`player_id`,`season_id`,`source`,`score`,`biz_id`) VALUES
(1,11,1,1,'JOIN',5,'SEED'),
(1,11,1,1,'RANK',10,'SEED'),
(1,11,1,1,'FIRST_WIN',5,'SEED'),
(1,11,1,1,'RANK',8,'SEED'),
(1,11,1,1,'REBUY',2,'SEED'),
(1,11,1,1,'RANK',12,'SEED');

INSERT IGNORE INTO `mk_notice` (`id`,`tenant_id`,`store_id`,`title`,`type`,`body1`,`sort`,`enabled`,`expire_at`) VALUES
(1,1,11,'周末听雨赛','ACTIVITY','周六 19:00 听雨赛，冠军 3 张精酿券。',10,1,'2027-01-31 23:59:59'),
(2,1,11,'会员日活动','NORMAL','每周三酒卡消费双倍段位分。',20,1,'2027-01-31 23:59:59');
