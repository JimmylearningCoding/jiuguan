-- 新顾客首次登录必须完成昵称/头像注册；老数据默认视为已完成，避免锁定已有账号。
ALTER TABLE `id_customer`
  ADD COLUMN `registration_completed` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '0待完善注册资料 1已完成' AFTER `avatar_url`;
