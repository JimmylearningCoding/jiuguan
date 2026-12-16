# 玩家资产：当日游戏卡使用汇总框

**日期**：2026-12-16  
**页面**：管理后台 → 玩家资产

## 一、页面变更

在资产顶部指标区，按以下顺序展示：

```text
游戏卡
酒卡
当日游戏卡使用
排位
```

新增框标题：

```text
当日游戏卡使用
```

显示：

```text
X 张
```

说明：

```text
今日比赛报名 / Rebuy / Add-on 扣减 · 不含人工调整与退款
```

资产指标区由 5 列改为 4 列，避免只有 3/4 个指标时出现空列。

## 二、统计口径

接口：

```text
GET /api/v1/players/{sid}/assets
```

返回新增字段：

```text
todayGameCardUsedCount
```

统计范围：

```text
当前门店
当前玩家
北京时间当日 00:00:00 ～ 次日 00:00:00
item_type = GAME_CARD
change_qty < 0
biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON')
```

计入：

```text
比赛报名扣游戏卡
比赛 Rebuy 扣游戏卡
比赛 Add-on 扣游戏卡
```

不计入：

```text
后台人工增加/扣减游戏卡
过期
退款/返卡
其他非比赛使用
```

这是当日**使用量**，不是净消耗；如果当天使用了游戏卡后又发生退回，使用量仍按实际扣减记录计算。

## 三、代码变更

后端：

```text
ItemLogMapper.todayGameCardUsed(...)
AssetService.summary(...) 填充 todayGameCardUsedCount
AssetSummary 增加 todayGameCardUsedCount
```

前端：

```text
AdminPlayers.vue
在酒卡与排位之间增加“当日游戏卡使用”汇总框
asset-metrics 调整为 4 列
```

## 四、验证结果

### 后端测试

```text
完整后端测试：114 个通过
```

新增测试：

```text
AssetServiceTest.summaryReturnsTodayGameCardUsageForPlayer
```

验证 `AssetService.summary` 会把 `ItemLogMapper` 返回的当日使用量写入 `AssetSummary`。

### 生产 API

玩家：

```text
hzmTest / P7343312507733
```

返回：

```text
todayGameCardUsedCount = 0
```

当前该玩家只有一条 2026-12-15 的人工游戏卡增加流水（ADJUST），不属于当日比赛使用，因此返回 0 符合口径。

### 生产页面

页面指标顺序：

```text
游戏卡：5 张
酒卡：0.0 张
当日游戏卡使用：0 张
排位：英勇青铜 0 分
```

说明文案显示：

```text
今日比赛报名 / Rebuy / Add-on 扣减 · 不含人工调整与退款
```

管理后台构建通过。
