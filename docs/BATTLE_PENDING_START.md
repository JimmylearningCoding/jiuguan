# 待付游戏卡玩家开局处理

**日期**：2026-12-16  
**页面**：荷官端 → 比赛 → 开放落座

## 一、问题确认

比赛玩家状态：

```text
1 = 已落座（绿色）
5 = 待付游戏卡（橙色）
```

原来的逻辑：

```text
荷官端 startBattle：
  只统计 status=1，绿色 >= 2 时弹出确认

后端 BattleService.start：
  只要存在 status=5，直接报错
  “仍有待付游戏卡的占座玩家，请先处理后开赛”
```

因此在“2 人绿色 + 2 人橙色”的情况下：

```text
前端认为 2 人绿色满足条件
后端因为存在橙色待付玩家拒绝开局
```

前后端校验不一致，且 4 人场景无法按预期开局。

## 二、调整后的规则

保留原最低人数规则：

```text
至少 2 人已落座（绿色 status=1）才能点击开局
```

同时增加待付玩家自动确认：

```text
开局时读取本场所有 status=5 的橙色玩家
为每名待付玩家扣本场报名游戏卡
扣卡成功后：
  status 改为 1
  ticketStatus 改为 PAID
  chips 初始化
  joinedAt 写入当前时间
  写入 JOIN 动作和 BATTLE_JOIN 审计
全部成功后：
  battle.status 改为 2
```

异常处理：

```text
任意一名待付玩家游戏卡不足
→ 开局失败，提示玩家姓名和“券卡余额不足”
→ 整个开局事务回滚，不会只扣部分玩家

任意一名待付玩家占座已超时
→ 开局失败，提示“占座已超时，请刷新后重试”
→ 不扣卡

待付玩家状态在开局过程中发生变化
→ 开局失败，提示刷新后重试
```

## 三、荷官端提示

确认开局时会显示：

```text
目前 2 人已落座
另有 2 人待付游戏卡，开局时会自动扣卡并确认报名
```

如果没有橙色玩家，保持原提示。

## 四、涉及代码

```text
server/src/main/java/com/somtop/modules/battle/application/BattleService.java
server/src/main/java/com/somtop/modules/battle/infrastructure/BattlePlayerMapper.java
web/apps/dealer/src/App.vue
server/src/test/java/com/somtop/modules/battle/application/BattleStartPendingPlayersTest.java
```

新增 Mapper 查询：

```text
BattlePlayerMapper.lockPendingPlayers
```

按比赛查询状态为 5、带玩家姓名/SID 的待付玩家，并使用 `FOR UPDATE` 锁定。

## 五、验证结果

### 1. 自动化测试

完整后端测试：

```text
118 个通过
```

新增 3 个测试：

```text
startsWithTwoGreenAndTwoOrangePendingPlayersAndSettlesCards
refusesStartWhenPendingPlayerLacksGameCards
refusesStartWhenPendingSeatExpiredWithoutCharging
```

覆盖：

```text
2 绿 + 2 橙能开局
2 名橙色玩家都扣游戏卡并转为已落座
2 名橙色玩家获得初始筹码
橙色玩家余额不足时拒绝开局
橙色玩家占座超时时不扣卡
```

### 2. 生产环境临时集成验证

临时创建比赛“待付开局验证”，并配置：

```text
玩家 hzmTest：绿色，已落座
玩家 lyhTest：绿色，已落座
玩家 密码注册测试：橙色，待付 1 张游戏卡
玩家 zzzzzz：橙色，待付 1 张游戏卡
```

调用开局接口后：

```text
开局成功
比赛状态：2（进行中）
4 名玩家全部 status=1
4 名玩家 ticketStatus=PAID
4 名玩家 chips=10000
```

橙色玩家的临时游戏卡扣减结果：

```text
玩家 5：1 张 → 剩余 0
玩家 9：1 张 → 剩余 0
```

绿色玩家的游戏卡未被额外扣减：

```text
玩家 10 hzmTest：保持 5 张
玩家 11 lyhTest：保持 3 张
```

验证完成后已清理临时数据：

```text
临时比赛及动作、桌、参赛行、工时、审计
临时给两名橙色玩家各加的 1 张游戏卡及流水
临时扣卡流水
```

最终确认：

```text
临时比赛数据：0
玩家 5 游戏卡：0 张
玩家 9 游戏卡：0 张
玩家 10 hzmTest：5 张
玩家 11 lyhTest：3 张
```

### 3. 前端构建

```text
荷官端构建通过
```

## 六、仍保留的限制

```text
仍然要求至少 2 名绿色已落座玩家
橙色玩家不会自动计入最低 2 人
待付玩家占座超过 5 分钟会拒绝开局
待付玩家游戏卡不足会拒绝开局
荷官仍可取消待付占座
```

如果希望“1 绿 + 2 橙”也能开局，或希望橙色玩家不自动扣卡，需要另行确认产品规则。
