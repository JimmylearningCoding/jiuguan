# 经营数据汇总复刻记录

**对照**：`https://manager.somtop.tv/finance/business-data`（只读查看）  
**目标**：按日期/玩家汇总实收、消费、资产、券卡消耗、趋势、榜单和业务明细。

## 一、线上页面

```text
经营数据汇总
分清实际收款、客户消费与资产存量，每项数据均可追溯

筛选
  开始日期 / 结束日期（含当天）
  玩家 ID / 玩家昵称
  趋势粒度：按日 / 按周 / 按月
  查询
  快捷日期：今日 / 昨日 / 本周 / 本月 / 近30天

指标卡
  在线净实收 / 在线收款 / 现金退款 /
  已结算消费净额 / 余额消费退回 / 券卡净消耗

Tab
  经营概览 / 经营趋势 / 消费榜单 /
  业务明细 / 当前道具库存 / 收款与消费拆分
```

## 二、我们的实现

- `AdminBusinessData.vue`
- 日期/玩家筛选
- 快捷日期
- 指标卡
- 趋势柱状图 + 明细表
- 消费榜单
- 业务明细
- 当前道具库存
- 收款/消费拆分
- 统计口径

## 三、后端

新增：

```text
GET /api/v1/business-data/summary
```

参数：

```text
start / end / groupBy / playerSid / nickname
```

返回：

```text
summary
currentAssets
trend
ticketConsumption
rankings
details
rules
warnings
```

## 四、表模型

不需要新增表，复用：

```text
pm_payment          已确认收款
pm_refund           成功退款
pm_recharge         充值
as_wallet_log       余额消费/退回/人工入账
as_item_log         券卡核销/退还
as_item_batch       当前有效券卡
mk_gift_voucher     有效礼包
as_debt             待补欠费
as_player           玩家
it_item             道具类型/名称
```

## 五、统计口径

- 实收：系统确认充值与商品直接付款，扣除现金退款。
- 余额、券卡消费不重复计实收。
- 消费净额：直接付款 + 钱包消费 − 退款。
- 券卡只统计数量，不折算现金。
- 当前资产/库存是快照，不随日期回溯。
- 日期按北京时间自然日。

## 六、验证

新增：

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/business_data_smoke.py
```

9 项 PASS：

- 登录
- 汇总接口
- 指标字段
- 趋势
- 当前资产
- 票卡消耗
- 消费榜单
- 业务明细
- 统计口径

全量 **346 PASS**。

## 七、差异/边界

| 项 | 当前 |
| --- | --- |
| 经营概览/趋势/榜单/明细/库存 | 已完成 |
| 收款与消费拆分 | 已完成基础拆分 |
| 在线支付 | 本期不接，线上实收为 0 |
| 团购平台销售/手续费 | 未接入，不计入 |
| 消费者榜单 | 当前按钱包消费聚合；直接付款榜后续可补 |
| 周/月趋势 | 参数支持，后端当前按日生成 |
| 详情导出 | 走报表导出模块，不在本页 |
