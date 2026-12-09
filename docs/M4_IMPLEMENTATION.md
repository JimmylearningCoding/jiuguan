# M4 实施与验证报告：订单 / 线下收款 / 退款 / 对账

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：现场点单、顾客自提单、订单交付/取消、线下收款、退款、收款流水、日汇总、欠费。

## 一、结论

M4 已完成并通过 **32 项端到端断言**；M1–M4 合计 **143 项**。

- 后端 `mvn test` / `mvn package` 通过。
- Flyway V6 执行通过。
- 一单完整闭环已跑通：下单 → 收款 → 交付 → 部分退款 → 全额退款。
- 顾客自提单：顾客提交 → 荷官 CASH 收款 → 交付 → 退款。
- BALANCE/TICKET/CASH 收款均已验证；DEBT/COMP 已支持但未纳入自动断言。

## 二、数据库变更（V6__m4_order_payment.sql）

| 变更 | 说明 |
| --- | --- |
| `od_order.idempotency_key` | 创建订单幂等唯一键 |
| `pm_refund.idempotency_key` | 退款幂等唯一键 |
| 新权限 | `order:create/deliver/cancel`、`payment:create/refund` |
| 授权 | OWNER 全部；MANAGER/DEALER 可下单/收款/交付/退款 |
| 表数量 | 不新增表；仍为 70 张 |

## 三、API 清单

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/v1/orders` | `order:view` | 后台订单列表/筛选 |
| POST | `/api/v1/orders` | `order:create` | 荷官/后台现场点单；需幂等键 |
| GET | `/api/v1/orders/{id}` | `order:view` | 订单详情（明细/收款/退款） |
| POST | `/api/v1/orders/{id}/pay` | `payment:create` | 线下收款；需幂等键 |
| POST | `/api/v1/orders/{id}/deliver` | `order:deliver` | 确认送达 |
| POST | `/api/v1/orders/{id}/cancel` | `order:cancel` | 取消；已收款自动全额退款 |
| POST | `/api/v1/orders/{id}/refund` | `payment:refund` | 部分/全额退款；需幂等键 |
| GET | `/api/v1/payments/ledger` | `payment:view` | 收款流水（日期/方式） |
| GET | `/api/v1/payments/summary` | `payment:view` | 日汇总（总额/退款/净额/方式） |
| GET | `/api/v1/customer/orders` | `customer:self` | 顾客本人订单 |
| POST | `/api/v1/customer/orders` | `customer:self` | 顾客自提单（不支付） |
| GET | `/api/v1/customer/orders/{id}` | `customer:self` | 顾客本人订单详情 |

## 四、订单状态与收款规则

```text
od_order.status:
0 待处理 ──收款──> 0/1 ──交付──> 2 已完成
   │                  │
   └────取消(未收款)──> 3 已关闭
                      └──全额退款──> 4 已退款
```

| 规则 | 说明 |
| --- | --- |
| 下单 | 校验商品上架、SKU 归属、数量；保存商品/价格快照；总价=单价×数量 |
| 顾客自提单 | 只能为本人下单；不收款；等荷官确认 |
| 收款 | 线下 POS/CASH/TRANSFER/BALANCE/TICKET/DEBT/COMP；不接网关、不记 POS 终端号/参考号/小票号 |
| BALANCE | 扣钱包本金/赠金，写 `as_wallet_log` |
| TICKET | 扣券卡批次，写 `as_item_log` |
| DEBT | 建欠费，写 `as_debt`/`as_debt_log` |
| 交付 | 必须已收满；写 `completed_at` |
| 退款 | 荷官直接操作，不设审批/固定上限；部分/全额 |
| 退款资产 | BALANCE 退回钱包；TICKET 补券；CASH/POS 只登记 |
| 取消 | 未收款 → 关闭；已收款 → 全额退款 |
| 幂等 | 下单/收款/退款均有唯一键；重复请求不重复扣款/退款 |
| 对账 | 收款流水 + 退款流水；日汇总按 `paid_at`/`refunded_at` |

## 五、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m2_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m3_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m4_smoke.py
```

| 套件 | 结果 |
| --- | --- |
| M1 | 46/46 |
| M2 | 29/29 |
| M3 | 36/36 |
| M4 | 32/32 |
| 合计 | **143** |

M4 实测：

```text
下单(7600) → BALANCE 收款 → 交付
→ 部分退款 2000 → 剩余 5600 全额退款 → 钱包恢复
顾客自提单(1000) → CASH 收款 → 交付 → CASH 退款
TICKET 收款 → 券卡扣减
未收款取消 → 关闭
缺幂等键/非法方式/超退 → 400
收款流水/日汇总 → 通过
```

## 六、已知边界

| 项 | 说明 |
| --- | --- |
| 按商品明细退款 | 当前按金额退款，`od_order_item.refund_qty` 未回写；M6 补按行退 |
| DEBT 退款 | 欠费支付后退款只登记退款，不自动冲欠费；M8 财务补 |
| TICKET 退款 | 需退款时传 `ticketItemId`；自动从原支付快照映射待补 |
| 支付设置 | 收款方式固定枚举；后台收款设置页待 M6 |
| 顾客取消 | 顾客只能提交/查看，取消由荷官操作 |
| 库存 | 商品无库存扣减；实物库存/核销在 M6/M8 |
| 对账 UI | 已有 ledger/summary API；后台页面待 M6 |
| 多笔收款 | 当前一单可多笔 pay，但退款默认取第一笔；M8 对账补 |

## 七、下一步

M5：平台运营端（开店向导/租户/门店/套餐/授权/模板/平台审计）。
