> **2026-12-16 后续修订**：礼包内容统一为游戏卡/酒卡/实物；历史 TICKET 内容通过 V39 迁移为游戏卡；礼包单位改为下拉；奖励物品支持新增/编辑/库存调整；详见 `GIFT_MANAGEMENT_IMPROVEMENT.md`。

# 礼包管理 / 段位系统复刻记录

**对照**：`https://manager.somtop.tv/orders/rewards`、`/activity/rank-system`（只读查看）  
**目标**：礼包内容/奖励/启停，赛季、段位、段位礼包、模板积分规则。

## 一、礼包管理

线上结构：

```text
礼包管理
├── 礼包 / 奖励物品 / 碎片
├── 启用中 / 已停用
├── 全部分类
├── 新增礼包
└── 表格
    名称 / 分类 / 简介 / 单位 / 持有人数 / 持有份数 / 状态 / 操作
```

新增/编辑弹窗：

```text
类型（礼包）
名称
分类（通用/比赛/会员）
单位
启用
简介
图标
礼包内容（奖励类型/道具/数量/有效天数）
```

我们的实现：

- `AdminGifts.vue`
- 礼包 / 奖励物品 Tab
- 启用中 / 已停用
- 分类筛选
- 新增/编辑礼包
- 礼包内容多条奖励
- 图标上传/URL
- 持有人数/持有份数
- 礼包启停接口

### 表模型

已有：

```text
mk_gift
mk_gift_content
mk_gift_voucher
mk_gift_redeem
mk_reward_product
```

本次补：

```sql
-- V21
ALTER TABLE mk_gift ADD COLUMN icon_url VARCHAR(500) NULL;
```

不需要新增表。

### 接口

```text
GET   /api/v1/gifts
POST  /api/v1/gifts
PUT   /api/v1/gifts/{id}
PATCH /api/v1/gifts/{id}/status
GET   /api/v1/gifts/reward-products
POST  /api/v1/gifts/reward-products
PUT   /api/v1/gifts/reward-products/{id}
GET   /api/v1/gifts/holdings
GET   /api/v1/gifts/records
GET   /api/v1/gifts/vouchers?playerSid=
POST  /api/v1/gifts/{id}/issue
POST  /api/v1/gifts/redeem
```

## 二、段位系统

线上结构：

```text
段位系统
├── 安排停用 / 保存配置
├── 当前赛季 / 下个赛季
├── 赛季名称 / 开始日期 / 结束日期
├── 段位与礼包
│   └── 序号 / 图标 / 头像框 / 名称 / 累计积分 /
│       复活额外筹码 / 礼包内容 / 操作
├── 门店连续规则
└── 比赛模板积分
    └── 上桌 / Rebuy / 名次 / 每日首胜 / 连胜
```

我们的实现：

- `AdminRankSystem.vue`
- 当前赛季 / 下个赛季
- 赛季名称、开始/结束日期
- 段位表：图标、头像框、名称、门槛分、复活筹码、礼包内容
- 增加/删除段位
- 每段位多条奖励
- 比赛模板积分：
  - 上桌分
  - Rebuy 分
  - 首胜名次/分数
  - 前三名分数
  - 连胜开关
- 导入默认段位
- 同步到下个赛季
- 保存配置

### 表模型

已有：

```text
rk_season
rk_tier
rk_tier_reward
rk_score_log
```

本次补：

```sql
-- V20
ALTER TABLE rk_season ADD COLUMN config_json JSON NULL;
ALTER TABLE rk_tier ADD COLUMN tier_code VARCHAR(64) NULL;
ALTER TABLE rk_tier ADD COLUMN sort INT NOT NULL DEFAULT 0;
```

`config_json` 保存：

```text
attendanceBonuses
topThreeBonuses
absenceDeductions
templateRules
```

`templateRules` 字段：

```text
templateId
streakEnabled
participationScore
rebuyScore
firstWinTopN
firstWinScore
placementScores[1,2,3]
```

### 接口

```text
GET  /api/v1/rank/system
PUT  /api/v1/rank/system
POST /api/v1/rank/system/import-defaults?seasonId=
POST /api/v1/rank/system/sync-next
GET  /api/v1/rank/overview
GET  /api/v1/rank/reward-logs
```

## 三、验证

新增：

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/gift_rank_smoke.py
```

14 项 PASS：

- 登录
- 礼包列表
- 持有人数/持有份数/内容字段
- 礼包停用
- 停用持久化
- 恢复启用
- 奖励物品
- 持有明细
- 变动记录
- 变动类型筛选
- 分类字段
- 段位系统
- 段位列表
- 模板积分规则

手工/接口验证：

- 新建礼包 + 内容
- 礼包启停
- 段位保存（6 个段位）
- 模板积分规则加载
- 段位奖励读写
- 界面手工验证：
  - “+ 添加奖励”弹窗添加礼包
  - “增加档位”生成连续规则行
  - “配置名次奖励”打开模板积分弹窗
  - 图标/头像框“上传”按钮

全量 **326 PASS**。

## 四、差异/后续

| 项 | 当前 |
| --- | --- |
| 碎片 | 线上是独立 itemType=8；当前礼包模块以礼包/奖励物品为主，碎片独立页暂未展开 |
| 礼包内容类型 | 游戏卡 GAME_CARD / 酒卡 DRINK_CARD / 实物 PHYSICAL；旧 TICKET 内容已迁移 |
| 奖励物品 CRUD | 已完成：新增、编辑、库存调整、状态/允许兑换；库存调整写流水 |
| 礼包持有明细/变动记录 | 已完成：按玩家/礼包聚合 + 发放/核销流水 |
| 段位头像/头像框 | 支持 URL，未做图片裁剪/上传组件 |
| 门店连续规则 | config_json 保留并读取；UI 未完整展开奖励/扣分配置 |
| 赛季继承 | 数据字段保留；UI 暂未提供继承比例编辑 |
| 模式切换/安排停用 | 线上有模式切换；当前保留段位模式，不做模式切换 |
| 默认段位 | 导入生成 42 个通用段位，未内置线上全部图标素材 |
