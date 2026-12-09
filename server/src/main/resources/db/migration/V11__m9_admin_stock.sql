-- M9: 实物奖励库存 + 礼包库存种子
INSERT IGNORE INTO `mk_reward_product` (`id`,`tenant_id`,`store_id`,`name`,`unit`,`stock`,`allow_redeem`,`status`) VALUES
(1,1,11,'限定徽章','枚',10,1,1);

INSERT IGNORE INTO `mk_gift` (`id`,`tenant_id`,`store_id`,`name`,`category`,`description`,`unit`,`status`) VALUES
(3,1,11,'限定徽章礼包','GENERAL','实物徽章 1 枚，核销后扣库存','份',1);

INSERT IGNORE INTO `mk_gift_content` (`id`,`tenant_id`,`store_id`,`gift_id`,`reward_type`,`reward_item_id`,`quantity`,`expire_days`) VALUES
(5,1,11,3,'PHYSICAL',1,1,30);
