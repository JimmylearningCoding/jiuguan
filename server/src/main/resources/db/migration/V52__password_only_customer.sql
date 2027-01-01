ALTER TABLE id_customer ADD COLUMN password_only TINYINT NOT NULL DEFAULT 0 COMMENT '免短信注册，禁止自动认领历史玩家';
