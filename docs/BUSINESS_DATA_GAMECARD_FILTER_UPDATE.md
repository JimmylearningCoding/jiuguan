# 经营数据汇总迭代记录：移除趋势粒度 / 玩家范围 / 游戏卡与酒卡

**日期**：2026-12-16  
**页面**：管理后台 → 经营数据汇总

## 一、移除趋势粒度

已移除：

```text
前端“趋势粒度”下拉框
前端请求中的 groupBy 参数
后端 summary 接口的 groupBy 参数
后端响应中的 groupBy 字段
```

现在趋势固定按北京时间自然日生成，每行一条日期。

旧客户端如果仍传 `groupBy=week`，后端会忽略该参数；趋势仍按日返回。

## 二、玩家筛选更明确

### 默认范围

玩家筛选留空时：

```text
玩家 SID = 空
玩家昵称 = 空
统计范围 = 全部玩家
```

页面新增：

```text
统计范围：全部玩家
```

玩家筛选输入框 placeholder 改为：

```text
留空 = 全部玩家
```

### 筛选提示

```text
玩家 SID 精确匹配
玩家昵称按包含匹配，取第一个结果
两者同时填写时以 SID 为准
```

### 实际应用范围

后端返回：

```json
"playerFilter": {
  "mode": "PLAYER",
  "playerId": 10,
  "sid": "P7343312507733",
  "nickname": "hzmTest"
}
```

页面显示：

```text
统计范围：SID P7343312507733 · hzmTest
```

增加“清空玩家”按钮。

### 找不到玩家不再静默统计全部玩家

以前 SID/昵称没有匹配时，`playerId` 为 null，会退化成全店统计。现在返回 400：

```text
未找到玩家 SID：NO_SUCH_PLAYER
```

或：

```text
未找到昵称匹配的玩家：xxx
```

同时，消费榜单也按玩家筛选范围生效。

## 三、游戏卡与酒卡统一口径

### 游戏卡

```text
item_type = GAME_CARD
用途：比赛入场、报名、Rebuy、Add-on
单位：张
```

统计：

```text
游戏卡消耗
游戏卡退还（REFUND / BATTLE_REFUND）
游戏卡净消耗
当前有效游戏卡
```

### 酒卡

```text
item_type = DRINK_CARD
用途：酒品/饮料兑换
单位：Units
展示换算：1000 Units = 1 张酒卡
```

统计：

```text
酒卡消耗 Units
酒卡退还 Units
酒卡净消耗 Units
当前有效酒卡 Units
```

页面展示为“3.0 张”这类格式。

### 旧 TICKET

旧 `TICKET` 不再计入游戏卡或酒卡：

```text
TICKET 不进入游戏卡消耗/净消耗/当前游戏卡
TICKET 不进入酒卡消耗/净消耗/当前酒卡
```

库存明细中如果仍有旧 TICKET 资产，类型会显示为“旧券”。

### 页面调整

```text
“券卡净消耗” → “游戏卡 / 酒卡净消耗”
“有效酒水券 / 酒卡” → “有效游戏卡 / 酒卡”
“各类票卡消耗” → “游戏卡与酒卡消耗”
“当前有效道具库存” → “当前有效资产库存”
“券消耗 / 卡消耗” → “游戏卡消耗 / 酒卡消耗”
```

## 四、验证结果

### 后端测试

```text
完整后端测试：108 个通过
```

新增测试覆盖：

```text
无效玩家 SID 不退回全店统计
无效玩家昵称不退回全店统计
```

### 生产 API

```text
2026-12-01 ～ 2026-12-16：
  playerFilter.mode = ALL
  trend 行数 = 16
  响应无 groupBy
  当前游戏卡 = 5 张
  当前酒卡 = 0.0 张
  游戏卡净消耗 = 0 张
  酒卡净消耗 = 3.0 张

2026-12-15：
  酒卡消耗 = 3000 Units（3.0 张）
  酒卡净消耗 = 3000 Units（3.0 张）
  酒卡消耗明细 = 酒卡 3000 Units
  趋势行 = 2026-12-15 / 3000 Units

玩家筛选：
  P7343312507733 → mode=PLAYER, playerId=10, nickname=hzmTest
  hzmTest → 同一玩家
  NO_SUCH_PLAYER → 400 未找到玩家 SID
  groupBy=week 旧参数 → 被忽略，趋势仍为 16 条日数据
```

### 页面验证

```text
页面不存在“趋势粒度”
统计范围初始显示“全部玩家”
玩家 SID 输入“NO_SUCH_PLAYER”查询 → 页面显示错误
点击“清空玩家” → 输入清空、统计范围恢复“全部玩家”
输入 P7343312507733 查询 → 统计范围显示 SID + hzmTest
趋势表头显示“游戏卡消耗 / 酒卡消耗”
库存页显示资产“游戏卡 5 张”
页面不再出现“酒水券”
游戏卡与酒卡消耗表显示酒卡 3.0 张
```

前端构建通过，后端接口已重启生效。

## 五、涉及文件

```text
server/src/main/java/com/somtop/modules/finance/application/BusinessDataService.java
server/src/main/java/com/somtop/modules/finance/api/BusinessDataController.java
server/src/test/java/com/somtop/modules/finance/application/BusinessDataServiceTest.java
server/scripts/business_data_smoke.py
web/apps/admin/src/AdminBusinessData.vue
web/apps/admin/src/App.vue
web/apps/admin/src/AdminOps.vue
docs/BUSINESS_DATA_MODULE.md
```
