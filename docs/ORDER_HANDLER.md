# 吧台订单经手人展示

**日期**：2026-12-17  
**范围**：吧台订单 / 全部订单列表、订单展开明细、订单 API

## 需求

在吧台订单表格中，于「位置」后面、「类型」前面增加「经手人」列；展开明细中也显示经手人信息，便于确认订单由谁处理。

## 数据口径

原有 `od_order.operator_id` 不能直接作为经手人展示：

```text
顾客通过 H5 下单时，operator_id 记录的是顾客 ID；
套餐 POS 订单由员工确认时，operator_id 记录的是员工 ID；
两类 ID 可能撞号，不能可靠区分员工和顾客。
```

本次新增独立字段：

```text
od_order.handler_id  经手人（员工ID）
```

写入规则：

```text
员工创建订单：记录当前员工
套餐 POS 确认：记录确认套餐的员工
顾客 H5 创建饮品订单：先为空，确认送达时记录当前员工
确认送达：记录执行确认送达的员工
```

查询接口追加：

```text
handlerId
handlerName
handlerUsername
```

显示规则：

```text
优先显示员工昵称；
昵称不存在时显示员工账号；
待处理/配送中且尚未记录经手人时显示“待确认”；
已完成但没有经手人记录时显示“—”。
```

## 历史数据回填

迁移：

```text
V46__order_handler.sql
```

从 `sys_audit_log` 中取每个订单最新的 `ORDER_DELIVER` 记录，将该审计记录的 `user_id` 回填到 `od_order.handler_id`。

已验证回填结果：

```text
订单 17 → 发牌员jason（POS 套餐）
订单 15 → Jason（饮品）
订单 13 → 生产荷官（饮品）
订单 16 → 待确认（订单仍在配送中）
```

## 管理后台

表格列：

```text
订单 ID / 玩家 / 玩家昵称 / 商品 / 位置 / 经手人 / 类型 / 状态 / 下单时间 / 支付 / 操作
```

展开明细：

```text
订单 #17 应收 ... 已收 ... 经手人 发牌员jason（jason fapai）
```

确认送达弹窗：

```text
确认后订单状态将变为“已完成”，并记录当前账号为经手人。
```

## 验证结果

```text
后端测试：118 个通过
管理后台构建：通过
生产 Flyway：V46 成功执行
```

浏览器实测：

```text
表头 12 列
每行 12 个单元格
经手人位于“位置”之后、“类型”之前
订单 17 显示 发牌员jason
订单 16 配送中显示 待确认
订单 15 显示 Jason
展开订单 17 明细显示 经手人 发牌员jason（jason fapai）
```

接口实测：

```text
订单 17 handlerId=11 handlerName=发牌员jason handlerUsername=jason fapai
订单 16 handlerId=null，待确认
订单 15 handlerId=10 handlerName=Jason
```
