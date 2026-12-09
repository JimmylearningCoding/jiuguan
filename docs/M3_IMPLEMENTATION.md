# M3 实施与验证报告：比赛模板 / 场地 / 比赛作业

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：比赛模板、牌桌/卡座、建赛、开放落座、报名、选座、开局、Rebuy、掉落、退赛、结算、作废、工时。

## 一、结论

M3 已完成并通过 **36 项端到端断言**；M1+M2+M3 合计 **111 项**。

- 后端 `mvn test` / `mvn package` 通过。
- Flyway V5 执行通过。
- 一场完整比赛（建赛→报名→落座→开局→Rebuy→掉落→补座→结算）已跑通。
- 已结算作废：荷官 **403**，店长/老板可确认作废。
- 报名/Rebuy 扣券、名次奖励发券均走 M2 账本与流水。

## 二、数据库变更（V5__m3_battle.sql）

| 项 | 内容 |
| --- | --- |
| 场地种子 | 1/2/3 号桌；A1/A2 卡座；座位码示例 |
| 模板种子 | 听雨赛、听花赛、超级一命通关；含门票/Rebuy/奖励配置 |
| 模板快照 | 每个模板写 `bt_template_version` |
| 幂等 | `bt_battle_action.idempotency_key` 唯一键 |
| 表数量 | 不新增表；仍为 70 张 |

模板配置示例：

```json
{
  "ticketItemId": 1001,
  "ticketQty": 1,
  "rebuyItemId": 1001,
  "rebuyQty": 1,
  "rebuyLimit": 3,
  "rebuyIntervalMinutes": 0,
  "allowDebt": false,
  "startingChips": 10000,
  "rankRewards": [
    {"rank": 1, "itemId": 1001, "qty": 3},
    {"rank": 2, "itemId": 1001, "qty": 2}
  ]
}
```

## 三、API 清单

### 模板/场地

| 方法 | 路径 | 权限 |
| --- | --- | --- |
| GET/POST/PATCH | `/api/v1/battle-templates[/{id}]` | `battle:view` / `battle:create` |
| GET/POST | `/api/v1/rooms` | `battle:view` / `battle:create` |
| GET/POST | `/api/v1/booths` | `battle:view` / `battle:create` |

### 比赛作业

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET/POST | `/api/v1/battles` | `battle:view` / `battle:create` | 列表/建赛 |
| GET | `/api/v1/battles/{id}` | `battle:view` | 详情（桌/玩家/配置） |
| POST | `/api/v1/battles/{id}/open-seating` | `battle:create` | 开放落座 |
| POST | `/api/v1/battles/{id}/start` | `battle:create` | 开局（至少 1 人落座） |
| POST | `/api/v1/battles/{id}/players` | `battle:create` | 报名/代加 |
| POST | `/api/v1/battles/{id}/players/{sid}/seat` | `battle:create` | 选座/补座 |
| POST | `/api/v1/battles/{id}/players/{sid}/rebuy` | `battle:create` | Rebuy；需幂等键 |
| POST | `/api/v1/battles/{id}/players/{sid}/drop` | `battle:create` | 掉落，释放座位 |
| POST | `/api/v1/battles/{id}/players/{sid}/withdraw` | `battle:create` | 退赛，释放座位 |
| POST | `/api/v1/battles/{id}/settlement` | `battle:settle` | 结算；需幂等键 |
| POST | `/api/v1/battles/{id}/void` | `battle:void` | 作废；需幂等键 |
| GET | `/api/v1/battles/{id}/work-logs` | `battle:view` | 工时 |

## 四、状态机

```text
bt_battle.status:
0 未开始 ──open-seating──> 1 开放落座 ──start──> 2 进行中 ──settle──> 3 已结算
   │                         │                       │
   └────────────void─────────┴────────void───────────┘──> 4 已作废
```

- 报名允许 `0/1`；开局要求 `1`；Rebuy/掉落/退赛/结算要求 `2`。
- 已结算作废：`battle:void` + 店长/老板校验；荷官直接 403。
- 已结算作废不自动冲正已发奖励，M3 明确为人工冲正（M8 财务补自动冲正）。

## 五、关键规则

1. **报名扣票**：模板 `ticketItemId/ticketQty`；调用 M2 `consumeItemForBiz`；失败且 `allowDebt=true` 才建欠费。
2. **重复报名**：`bt_battle_player` 唯一键；重复请求不重复扣票。
3. **选座**：校验牌桌属于比赛、座位号范围、座位占用；进行中只允许给未落座/掉落玩家补座。
4. **Rebuy**：状态 `PLAYING`；`rebuyCount < rebuyLimit`；扣 `rebuyItemId`；接口幂等键防重复。
5. **掉落/退赛**：清空 `table_id/seat_no`，释放座位；退赛状态 3。
6. **结算**：单事务更新名次/分数/比赛状态；按 `rankRewards` 发券；写工时；动作幂等。
7. **作废**：原因必填；已结算需店长/老板；动作幂等。
8. **审计**：建赛/报名/Rebuy/退赛/结算/作废写 `sys_audit_log`；每步写 `bt_battle_action`。

## 六、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m2_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m3_smoke.py
```

结果：

- M1：46/46 PASS
- M2：29/29 PASS
- M3：36/36 PASS
- 合计：**111 项 PASS**

M3 覆盖：模板/牌桌列表、建新桌、建赛、开放落座、报名、重复报名不重复扣票、选座、开局、Rebuy、Rebuy 幂等、掉落后清座、补座、结算、奖励发券、结算幂等、工时、已结算作废荷官 403/店长 200、未结算作废、退赛清座、空桌/缺幂等键 400。

## 七、已知边界

| 项 | 说明 |
| --- | --- |
| 已结算作废奖励冲正 | 当前只改状态，奖励人工冲正；M8 补自动反向流水 |
| 5 分钟 Rebuy 防重 | 配置字段已有；M3 种子 interval=0，定时/防重逻辑待补 |
| 多桌平衡 | 多桌建赛已支持；自动分桌/并桌在 M6 补 |
| 工时列表 | 当前只返回操作人的工时；M6/M8 扩为按比赛/荷官列表 |
| 比赛后台页 | 后端 API 完成；管理后台比赛页/荷官端 H5 在 M6 接 |
| 欠费金额 | 当前按门票数量 × 100 分估算；正式按门票价格/规则计算 |

## 八、下一步

M4：订单与线下收款（点单/交付/取消/退款/收款/欠费/日对账），复用 M2 资产账本与 M3 比赛上下文。
