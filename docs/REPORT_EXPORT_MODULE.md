# 报表导出复刻记录

**对照**：`https://manager.somtop.tv/finance/exports`（只读查看）  
**目标**：五类门店经营/兑付报表，按日期和商品/酒水券筛选，导出带「报表说明」工作表的 XLSX。

## 一、页面

```text
报表导出
听花酒馆（桥南店） · 门店经营与兑付对账

01 奖励商品兑货对账单
02 消费榜单
03 酒水券消费明细
04 奖励商品进销存流水
05 当前库存与待兑付汇总
```

每张卡：

```text
起止日期 / 商品或酒水券多选 / 导出 Excel /
查看统计规则与 N 个表头释义
```

## 二、导出接口

```text
GET /api/v1/reports
GET /api/v1/reports/{key}/export
  start / end / ticketIds / productIds
```

返回：

```text
application/vnd.openxmlformats-officedocument.spreadsheetml.sheet
```

每个文件包含：

```text
Sheet1 数据
Sheet2 报表说明
```

「报表说明」写入筛选条件、统计规则、全部表头释义。

## 三、表模型

已有：

```text
fn_report_export       导出记录
mk_reward_product      奖励实物库存
mk_gift_redeem         礼包核销
as_item_log            券卡核销/退券
as_player              玩家
it_item                道具
```

本次新增：

```sql
-- V22
CREATE TABLE mk_reward_product_log (
  id, tenant_id, store_id, product_id,
  stock_before, change_qty, stock_after,
  operation_type, biz_id, operator_id, remark,
  created_at, updated_at, ...
)
```

礼包核销实物时写入该流水，供「奖励商品进销存流水」导出。

## 四、报表数据

- 奖励商品兑货对账单：礼包核销/实物出库记录
- 消费榜单：按玩家聚合酒水券净核销
- 酒水券消费明细：逐笔核销/退券
- 奖励商品进销存流水：`mk_reward_product_log`
- 当前库存与待兑付汇总：当前 `mk_reward_product` 快照

## 五、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/report_smoke.py
```

11 项 PASS：

- 报表配置 5 张
- 5 类 XLSX 均生成
- 每份文件至少 2 个工作表

全量 **357 PASS**。

## 六、差异

| 项 | 当前 |
| --- | --- |
| 五类报表/Excel/说明页 | 已完成 |
| 商品/券多选 | 已完成 |
| 进销存流水 | 表已建，历史库存变动无回填 |
| 消费指数参考价 | 当前按套餐价格估算，非历史成交价 |
| 报表下载审计 | 写入 `fn_report_export` |
