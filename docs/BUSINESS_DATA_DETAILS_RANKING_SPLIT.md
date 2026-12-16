# 经营数据汇总进一步迭代：消费榜单 / 业务明细 / 收款与消费拆分

**日期**：2026-12-16  
**页面**：管理后台 → 经营数据汇总

## 一、消费榜单改为真实已结算消费净额

原实现只统计钱包消费：

```text
as_wallet_log.direction=2
biz_type IN (ORDER, BATTLE, REBUY)
```

现在按玩家汇总：

```text
商品直接付款
+ 钱包消费
− 现金退款
− 钱包退款
```

这四项与经营概览中的 `summary.consumptionCent` 口径一致。

返回值：

```text
sid
playerName
consumptionCent
```

同时继续应用当前玩家筛选；选中某个玩家时只计算该玩家。

## 二、业务明细拆分为资金流水与资产流水

原实现只有 `as_item_log` 资产流水。

现在接口新增：

```text
fundDetails
```

包含三类资金记录：

```text
RECHARGE 充值（pm_recharge）
PAYMENT  收款（pm_payment）
REFUND   退款（pm_refund，关联 pm_payment 定位玩家）
```

返回字段：

```text
id / bizType / bizId / playerId / sid / playerName
method / amountCent / bonusCent / status / remark / createdAt
```

管理后台“业务明细”页现在展示两个独立表格：

```text
资金流水：充值、收款、退款
资产流水：游戏卡、酒卡、旧券流水
```

两者都应用玩家筛选，时间范围分别为：

```text
充值：created_at
收款：COALESCE(paid_at, created_at)
退款：refunded_at
```

## 三、收款与消费拆分改为独立页面

原实现：

```vue
tab === 'overview' || tab === 'split'
```

两个 Tab 渲染同一套经营概览。

现在 `split` 使用独立内容：

```text
收款拆分
  在线充值实收
  商品直接收款
  现金退款
  在线净实收

消费拆分
  钱包消费
  商品直接付款
  现金退款
  钱包退款
  消费净额

非现金资产消耗
  游戏卡净消耗
  酒卡净消耗
  当前有效游戏卡
  当前有效酒卡
```

公式：

```text
在线净实收 = 在线充值实收 + 商品直接收款 − 现金退款
消费净额 = 钱包消费 + 商品直接付款 − 现金退款 − 钱包退款
```

经营概览不再与拆分页重复。

## 四、验证结果

### 后端测试

```text
完整后端测试：110 个通过
```

新增测试：

```text
无效玩家 SID/昵称不退回全部玩家
消费榜单合并直接付款、钱包消费、现金退款、钱包退款
资金流水合并充值、收款、退款并按时间倒序
```

### 生产 API

```text
start=2026-12-01&end=2026-12-16：
  playerFilter.mode = ALL
  fundDetails = []
  rankings = []
  details = 5 条（当前生产资产流水）
  assetConsumption = 1 条

玩家筛选 P7343312507733：
  playerFilter.mode = PLAYER
  details 全部为该玩家
  assetConsumption 为酒卡 3000 Units

当前生产 pm_payment / pm_refund / pm_recharge 均无记录：
  fundDetails 为空
  rankings 为空（没有资金消费记录）
```

### 页面验证

```text
消费榜单 tab 标题与口径说明正常
业务明细 tab 分成“资金流水”和“资产流水”
资金流水为空时显示“暂无资金流水”
资产流水显示 5 条，类型为酒卡/游戏卡，变动按张展示
“当前资产库存” tab 显示游戏卡 5 张
“收款与消费拆分” tab：
  显示收款拆分、消费拆分、非现金资产消耗
  不再出现经营概览内容
  显示两条公式
```

## 五、说明

当前生产没有 `pm_payment`、`pm_refund`、`pm_recharge` 数据，所以：

```text
资金流水为空
消费榜单为空
```

这是当前数据状态，不是接口错误。后端单测已经覆盖资金流水合并和消费榜单计算；一旦有收款/退款/充值数据，页面会按当前玩家和时间范围展示。

## 六、涉及文件

```text
server/src/main/java/com/somtop/modules/finance/application/BusinessDataService.java
server/src/test/java/com/somtop/modules/finance/application/BusinessDataServiceTest.java
web/apps/admin/src/AdminBusinessData.vue
server/scripts/business_data_smoke.py
docs/BUSINESS_DATA_MODULE.md
```
