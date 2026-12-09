# M2 实施与验证报告：玩家资产 / 商品套餐 / 酒卡 / 充值

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：玩家档案、钱包/赠金/券卡/欠费/流水、商品/套餐/酒卡、充值档位与充值登记、顾客资产查询。

## 一、结论

M2 已完成并通过 **29 项端到端断言**；叠加 M1 的 46 项，共 **75 项**。

- 后端 `mvn test` / `mvn package` 通过。
- Flyway V4 执行通过；表数量仍为 70（V4 只加权限/种子，不加表）。
- M1 的登录/权限/门店/审计全部回归通过。
- 钱包/券卡/欠费的幂等、越界、余额不足、跨角色权限均已验证。

## 二、数据库变更（V4__m2_assets_catalog.sql）

| 变更 | 说明 |
| --- | --- |
| 新权限 | `player:create/update`、`catalog:view/update`、`recharge:view/create` |
| 角色授权 | OWNER 全部；MANAGER 经营相关；DEALER 可建玩家/看商品 |
| 演示玩家 | `1005204`，关联顾客 1，门店 11 |
| 演示钱包 | 本金 1000.00 元、赠金 100.00 元 |
| 演示券卡 | 精酿券 10 张；酒卡 5000 Units（5 张） |
| 演示欠费 | 50.00 元，待补 |
| 商品 | 2 种券、酒卡、矿泉水、双人套餐；含 SKU 与套餐 BOM |
| 充值档位 | 100/20、500/100、1000/300（元/赠金） |

> 金额一律分；酒卡一律 Units（1000=1 张；500=0.5 张）。

## 三、API 清单

### 玩家/资产

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/v1/players` | `player:view` | 分页/关键字（SID/名称/手机号） |
| POST | `/api/v1/players` | `player:create` | 新建玩家 + 钱包 |
| GET | `/api/v1/players/{sid}` | `player:view` | 玩家 + 资产总览 |
| PATCH | `/api/v1/players/{sid}` | `player:update` | 编辑资料/状态 |
| GET | `/api/v1/players/{sid}/assets` | `player:view` | 钱包/赠金批次/券卡/欠费 |
| GET | `/api/v1/players/{sid}/assets/logs` | `player:view` | `type=wallet|item` |
| POST | `/api/v1/players/{sid}/wallet-adjustments` | `player:asset:adjust` | 手工余额调整；必须 `Idempotency-Key` |
| POST | `/api/v1/players/{sid}/item-adjustments` | `player:asset:adjust` | 券卡发放/扣减；必须幂等键 |
| POST | `/api/v1/players/{sid}/debts` | `player:asset:adjust` | 建欠费 |
| POST | `/api/v1/players/{sid}/debts/{id}/clear` | `player:asset:adjust` | 部分/全部清欠 |
| POST | `/api/v1/players/{sid}/debts/{id}/void` | `player:asset:adjust` | 作废欠费 |
| GET | `/api/v1/customer/assets` | `customer:self` | 顾客本人资产 |

### 商品/充值

| 方法 | 路径 | 权限 |
| --- | --- | --- |
| GET | `/api/v1/catalog` | `catalog:view` |
| GET | `/api/v1/catalog/public` | 登录用户（顾客可用） |
| POST/PATCH/DELETE | `/api/v1/catalog/categories[/{id}]` | `catalog:update` |
| POST/PATCH/DELETE | `/api/v1/catalog/items[/{id}]` | `catalog:update` |
| GET | `/api/v1/recharge-tiers` | `recharge:view` |
| POST/PATCH | `/api/v1/recharge-tiers[/{id}]` | `recharge:create` |
| POST | `/api/v1/recharges` | `recharge:create`；必须幂等键 |

## 四、关键规则

1. **钱包行锁**：`as_wallet ... FOR UPDATE`；扣减先本金、后赠金；赠金按批次到期顺序扣。
2. **不能负余额**：本金+赠金不足直接 422。
3. **赠金批次**：充值/手工赠金生成 `as_bonus_batch`，有有效期；扣赠金必须同步扣批次。
4. **券卡批次**：发放生成批次；扣减按到期先后；不足 422；酒卡 Units 不做小数。
5. **幂等**：钱包/券卡/充值必须 `Idempotency-Key`；重复请求返回首次结果，不重复扣减。
6. **流水**：`as_wallet_log` / `as_item_log` / `as_debt_log` 只追加；记录变动后余额/操作人/原因。
7. **审计**：调整/充值/欠费/清欠/作废写 `sys_audit_log`。
8. **顾客边界**：顾客可看本人资产；不能调资产/进后台。

## 五、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m2_smoke.py
```

结果：

- `mvn test`：通过（ArchUnit + TOTP + 权限 + 现有单测）。
- M1：**46/46 PASS**。
- M2：**29/29 PASS**。
- M2 覆盖：玩家创建、资产总览、钱包 credit/debit/幂等/越界/缺幂等键、券卡 credit/debit/幂等/不足、欠费建/部分清/作废/超清、充值/幂等/赠金批次对账、商品列表/建套餐/停用/非法类型、顾客资产/越权。

## 六、已知边界

| 项 | 说明 |
| --- | --- |
| 新顾客自动建玩家 | 当前顾客 1 有种子玩家；新顾客需门店先建玩家/绑定（M7 完善） |
| 规格组/规格值 | `it_option_group`/`it_option` 表已存在，M2 API 暂未暴露；M4 商品编辑补齐 |
| 商品编辑 | PATCH 需要完整 payload；后续改 JSON Merge Patch |
| 后台 UI | 玩家列表/资产调整/商品列表已接入；复杂商品编辑/批量导入待后续 |
| 对账任务 | 日结/批次过期任务在 M6 财务阶段 |
| 并发压测 | 行锁逻辑已实现；压测在 M9 |

## 七、下一步

M3：比赛模板/建赛/报名/落座/Rebuy/结算；会复用 M2 的券卡扣减与流水。
