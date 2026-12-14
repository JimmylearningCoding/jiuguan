# test2 比赛名次奖励核查与修复记录

**日期**：2026-12-14  
**环境**：阿里云生产 `somtop_prod`  
**涉及比赛**：`bt_battle.id = 2`，名称 `test2`  
**涉及模板**：`bt_template.id = 1`，名称 `听雨赛`

## 一、结论摘要

`test2` 的实际发奖内容与它创建时保存的模板快照 **v3 一致**：

| 名次 | 玩家 | 模板快照奖励 | 实际 `BATTLE_REWARD` |
|---|---|---|---|
| 1 | hzm（player_id 8） | 游戏卡 ×3 + 酒卡 ×3000 units（3 张） | 游戏卡 ×3 + 酒卡 ×3000 units |
| 2 | 2580（player_id 7） | 精酿啤酒券 ×2 + 酒卡 ×2000 units（2 张） | 精酿啤酒券 ×2 + 酒卡 ×2000 units |
| 3 | 12345（player_id 6） | 酒卡 ×1000 units（1 张） | 酒卡 ×1000 units |

另外，玩家 8 在结算后还获得了一条与比赛模板无关的记录：

```text
item 1001 精酿啤酒券 ×1
biz_type = TIER_REWARD
remark = 段位权益
```

这是段位系统在结算后按积分自动发放的段位奖励，不是 `BATTLE_REWARD` 名次奖励。若只统计比赛名次奖励，应过滤：

```sql
WHERE biz_type = 'BATTLE_REWARD'
```

## 二、时间线

从生产数据库和模板版本表还原：

```text
17:49:00  听雨赛初始版本 v1/v2
19:14:27  听雨赛保存为新版本 v3
          奖励改为：
            rank 1 = 游戏卡 3 + 酒卡 3000 units
            rank 2 = 精酿啤酒券 2 + 酒卡 2000 units
            rank 3 = 酒卡 1000 units
19:15:19  test2 创建，保存模板快照 v3
19:16:59  test2 自动结算
19:19:44  听雨赛保存为 v4
          但 v4 config 与 v3 config 完全相同
```

因此：

1. `test2` 使用的是创建时的 v3 快照，不是 v4；
2. 当前模板 v4 与 v3 的完整 config 经 JSON 深度比较没有差异；
3. 如果有人认为“模板后来改了，test2 应该自动变化”，这是当前系统的快照设计，不会回溯改变已创建/已结算比赛。

> 比赛详情页一直标注“创建比赛时保存的只读快照”。修改比赛模板只影响之后新建的比赛。

## 三、发现的问题

### 3.1 名次奖励的酒卡显示单位不一致

模板编辑器按“张”显示酒卡：

```text
酒卡 3 张
```

但比赛详情页直接显示原始 `units`：

```text
酒卡 × 3000
```

实际资产侧是 3000 units = 3 张，金额/数量没有错；但页面数字看起来与模板配置不一致。已修复比赛详情页的名次奖励显示：

- `DRINK_CARD` 类型按 units / 1000 显示为“张”；
- 保留 `items`、`packageItemId`、`drinkCardItemId` 等格式的展示；
- `rewardsByRank` 为空时正确回退到历史 `rankRewards`，避免旧模板详情显示“未配置”。

### 3.2 结算曾优先使用旧版 `rankRewards` 镜像

`BattleService.rankRewards()` 原逻辑：

```text
rankRewards 非空 → 直接使用 rankRewards
否则才使用 rewardsByRank
```

如果模板同时存在：

```text
rewardsByRank    （新格式，模板编辑器主数据）
rankRewards      （旧格式镜像）
```

且两者不一致，结算会优先使用旧镜像，造成实际发奖与模板新配置不一致。

已修改为：

```text
rewardsByRank 非空 → 使用 rewardsByRank
否则 → 回退兼容旧 rankRewards
```

这样模板编辑器的新格式始终是名次奖励的唯一权威来源。

### 3.3 模板编辑页缺少“快照不会回溯”的明确提示

模板名次奖励页之前显示：

```text
实际发奖需待现场结算接入后生效
```

这个提示已经过时。已改为明确提示：

```text
结算按创建比赛时保存的模板只读快照执行；
修改模板只影响之后新建的比赛，
不会回溯改变已经创建/已结算比赛的名次奖励。
```

## 四、实际操作建议

### 4.1 如果要验证新的名次奖励配置

先修改并保存模板，再：

```text
新建一场比赛（例如 test3）
→ 确认详情中的模板版本是保存后的新版本
→ 报名/落座/结算
→ 检查 as_item_log 中 biz_type='BATTLE_REWARD' 的记录
```

不要用已经创建或已经结算的 test2 验证新模板；它保留 v3 快照。

### 4.2 如果要判断玩家到底拿了什么奖励

按玩家/比赛查询：

```sql
SELECT l.player_id, l.item_id, l.change_qty, l.biz_type, l.remark, l.created_at
FROM somtop_prod.as_item_log l
WHERE l.biz_type IN ('BATTLE_REWARD', 'TIER_REWARD')
  AND l.created_at >= '2026-12-14 19:16:00'
ORDER BY l.id;
```

注意区分：

```text
BATTLE_REWARD  比赛模板名次奖励
TIER_REWARD    段位权益奖励
PACKAGE        套餐入账
BATTLE_JOIN    报名扣游戏卡
```

## 五、验证记录

- 后端完整测试：90 个测试通过；
- 新增 `canonicalRewardsByRankWinsOverStaleLegacyMirror` 测试，验证新格式优先于旧镜像；
- 管理端重新构建并部署；
- 生产后端重启后健康检查 `UP`；
- 四个生产域名首页均 `200`；
- 生产数据库 `test2` 历史奖励未改动、未撤销、未重算；
- 生产数据库核验：
  - 模板 v3 与 test2 快照奖励一致；
  - 实际 `BATTLE_REWARD` 与模板一致；
  - `TIER_REWARD` 单独记录为段位权益。

## 六、仍需确认

如果业务期望的“正确奖励”不是上面这组：

```text
第1名：游戏卡 3 + 酒卡 3 张
第2名：精酿啤酒券 2 + 酒卡 2 张
第3名：酒卡 1 张
```

请提供期望的每个名次、每个奖品、数量；当前生产数据只能证明：

- test2 使用 v3 快照；
- v3/v4 配置相同；
- 实际名次奖励与 v3 一致；
- 第1名额外多了段位权益奖励。

新配置请用新比赛验证，不修改已结算的 test2。
